package dev.logscope;

import java.time.Clock;
import java.util.*;
import java.util.stream.IntStream;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

record Input(@NotNull UUID id,
             @NotNull @Pattern(regexp="[a-z][a-z0-9-]{0,39}") String service,
             @NotNull @Pattern(regexp="/[a-zA-Z0-9._/{}/:-]{0,95}") String route,
             @NotNull @Min(100) @Max(599) Integer status,
             @NotNull @Min(0) @Max(3600000) Integer ms,
             @NotNull @Size(max=180) String detail) {}

@RestController
@RequestMapping("/api")
class Monitor {
    private final JdbcTemplate db;
    private final Clock clock;
    private final Pipeline pipeline;
    Monitor(JdbcTemplate db, Clock clock, Pipeline pipeline){this.pipeline=pipeline;this.db=db;this.clock=clock;}

    @PostMapping("/events")
    @ResponseStatus(HttpStatus.CREATED)
    void ingest(@RequestBody @Valid Input input){
        try {
            db.update("INSERT INTO samples(event_id,service,route,status_code,elapsed,detail,received) VALUES (?,?,?,?,?,?,?)",
                input.id(),input.service(),input.route(),input.status(),input.ms(),input.detail(),clock.millis());
            pipeline.accepted(input,clock.millis());
        }catch(DuplicateKeyException duplicate){
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
    }

    @Scheduled(fixedDelay=3600000)
    public void expire(){db.update("DELETE FROM samples WHERE received < ?",clock.millis()-86400000L);}

    @Scheduled(fixedDelay=60000)
    public void checkThreshold(){
        var stats=db.queryForMap("SELECT COUNT(*) AS n, COUNT(CASE WHEN status_code>=500 THEN 1 END) AS errors FROM samples WHERE received>=?",clock.millis()-300000);
        int n=((Number)stats.get("n")).intValue(), errors=((Number)stats.get("errors")).intValue();
        if(n>=10 && errors>=n*.1)pipeline.alert(errors,n);
    }

    @GetMapping("/panel")
    Panel panel(@RequestParam(defaultValue="false") boolean demo,
                @RequestParam(defaultValue="30") int minutes,
                @RequestParam(defaultValue="") String service,
                @RequestParam(defaultValue="") String route,
                @RequestParam(defaultValue="0") int status){
        if(!Set.of(15,30,60).contains(minutes))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        long now=clock.millis(), start=now-minutes*60000L+1;
        boolean useCache=!demo && minutes==30 && service.isEmpty() && route.isEmpty() && status==0;
        if(useCache){var cached=pipeline.cached();if(cached!=null)return cached;}
        var source=demo?Metrics.examples(now,minutes):db.query(
            "SELECT * FROM samples WHERE received BETWEEN ? AND ? ORDER BY received DESC,event_id",
            (rs,i)->new Sample(rs.getObject("event_id",UUID.class),rs.getString("service"),rs.getString("route"),
                rs.getInt("status_code"),rs.getInt("elapsed"),rs.getString("detail"),rs.getLong("received")),start,now);
        var services=source.stream().map(Sample::service).distinct().sorted().toList();
        var rows=source.stream().filter(e->service.isEmpty()||e.service().equals(service))
            .filter(e->route.isEmpty()||e.route().equals(route))
            .filter(e->status==0||e.status()==status).toList();
        Panel result=Metrics.panel(rows,start,minutes,services);
        if(useCache)pipeline.cache(result);
        return result;
    }

}
