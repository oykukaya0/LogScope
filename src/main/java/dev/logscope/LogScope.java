package dev.logscope;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import java.time.Clock;

@SpringBootApplication
@EnableScheduling
public class LogScope {
    @Bean Clock clock() {return Clock.systemUTC();}
    public static void main(String[] args) {SpringApplication.run(LogScope.class,args);}
}
