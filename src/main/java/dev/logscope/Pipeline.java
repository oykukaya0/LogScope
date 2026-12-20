package dev.logscope;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.bind.annotation.*;
import org.springframework.scheduling.annotation.*;

@Component
@EnableAsync
class Pipeline {
    private static final Logger log=LoggerFactory.getLogger(Pipeline.class);
    private final Environment env;
    private final ObjectProvider<StringRedisTemplate> redis;
    private final ObjectProvider<KafkaTemplate<String,String>> kafka;
    private final ObjectProvider<JavaMailSender> mail;
    private final ObjectMapper json;
    private final Live live;
    private final AtomicLong nextMail=new AtomicLong();

    Pipeline(Environment env,ObjectProvider<StringRedisTemplate> redis,
             ObjectProvider<KafkaTemplate<String,String>> kafka,ObjectProvider<JavaMailSender> mail,
             ObjectMapper json,Live live){
        this.env=env;this.redis=redis;this.kafka=kafka;this.mail=mail;this.json=json;this.live=live;
    }

    Panel cached(){
        if(!env.getProperty("scope.redis",Boolean.class,false))return null;
        try{
            var text=redis.getObject().opsForValue().get("logscope:v1:overview");
            return text==null?null:json.readValue(text,Panel.class);
        }catch(Exception e){log.warn("Redis unavailable, using SQL");return null;}
    }
    void cache(Panel panel){
        if(env.getProperty("scope.redis",Boolean.class,false))try{
            redis.getObject().opsForValue().set("logscope:v1:overview",json.writeValueAsString(panel),Duration.ofSeconds(3));
        }catch(Exception e){log.warn("Cache write skipped");}
    }

    @Async
    public void accepted(Input input,long received){
        if(env.getProperty("scope.redis",Boolean.class,false))try{
            redis.getObject().delete("logscope:v1:overview");
        }catch(Exception e){log.warn("Cache expiry deferred");}
        live.notifyPanels();
        try{
            var sample=new Sample(input.id(),input.service(),input.route(),input.status(),input.ms(),input.detail(),received);
            var text=json.writeValueAsString(sample);
            if(env.getProperty("scope.kafka",Boolean.class,false)){
                kafka.getObject().send("logscope.events",input.service(),text)
                    .whenComplete((result,error)->{if(error!=null)log.warn("Kafka publication failed");});
            }else index(text);
        }catch(Exception e){log.warn("Secondary export failed: {}",e.getClass().getSimpleName());}
    }

    void index(String text) throws Exception {
        String url=env.getProperty("scope.elastic","");
        if(url.isBlank())return;
        Sample s=json.readValue(text,Sample.class);
        RestClient.create(url).put().uri("/logscope/_doc/{id}",s.id())
          .contentType(org.springframework.http.MediaType.APPLICATION_JSON).body(text).retrieve().toBodilessEntity();
    }

    @Async
    public void alert(int failed,int count){
        String to=env.getProperty("scope.alert-to","");
        long now=System.currentTimeMillis(), next=nextMail.get();
        if(to.isBlank()||now<next||!nextMail.compareAndSet(next,now+900000))return;
        try{
            var msg=new SimpleMailMessage();
            msg.setFrom(env.getProperty("scope.alert-from","monitor@logscope.local"));
            msg.setTo(to);msg.setSubject("LogScope | HTTP 5xx");
            msg.setText("Last 5 minutes: "+failed+" server errors / "+count+" requests.");
            mail.getObject().send(msg);
        }catch(Exception e){log.warn("SMTP delivery failed");}
    }
}

@Component
@ConditionalOnProperty(name="scope.kafka",havingValue="true")
class IndexWorker {
    final Pipeline pipeline;
    IndexWorker(Pipeline pipeline){this.pipeline=pipeline;}
    @KafkaListener(topics="logscope.events",groupId="logscope-search")
    public void receive(String message) throws Exception {pipeline.index(message);}
}

@RestController
@ConditionalOnProperty(name="scope.elastic")
class Search {
    final RestClient client;
    Search(Environment env){client=RestClient.create(env.getRequiredProperty("scope.elastic"));}
    @GetMapping("/api/search")
    Map<?,?> search(@RequestParam String q){
        var match=Map.of("multi_match",Map.of("query",q,"fields",List.of("detail","service","route")));
        var query=Map.of("size",50,"query",match);
        return client.post().uri("/logscope/_search").contentType(org.springframework.http.MediaType.APPLICATION_JSON)
            .body(query).retrieve().body(Map.class);
    }
}
