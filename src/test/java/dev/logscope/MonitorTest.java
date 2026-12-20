package dev.logscope;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.BeforeEach;
import java.util.*;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:logs;MODE=PostgreSQL")
@AutoConfigureMockMvc
class MonitorTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @BeforeEach void clear(){db.update("DELETE FROM samples");}

    void send(UUID id,int code,int expected) throws Exception {
        String body="""
        {"id":"%s","service":"checkout","route":"/pay","status":%d,"ms":150,"detail":"test"}
        """.formatted(id,code);
        mvc.perform(post("/api/events").contentType("application/json").content(body))
            .andExpect(status().is(expected));
    }
    @Test void duplicateRetry() throws Exception {
        var id=UUID.randomUUID();send(id,200,201);send(id,200,409);
        mvc.perform(get("/api/panel")).andExpect(jsonPath("$.summary.total").value(1));
    }
    @Test void invalid() throws Exception {
        send(UUID.randomUUID(),700,400);
        mvc.perform(get("/api/panel?minutes=0")).andExpect(status().isBadRequest());
    }
    @Test void groupingAndFilters() throws Exception {
        for(int code:new int[]{404,500,500,503})send(UUID.randomUUID(),code,201);
        mvc.perform(get("/api/panel")).andExpect(jsonPath("$.summary.rate").value(75))
          .andExpect(jsonPath("$.incidents.length()").value(2))
          .andExpect(jsonPath("$.incidents[0].count").value(2));
        mvc.perform(get("/api/panel?service=checkout&route=/pay&status=500"))
          .andExpect(jsonPath("$.summary.total").value(2));
    }
    @Test void demoNeverWrites() throws Exception {
        mvc.perform(get("/api/panel?demo=true&minutes=15")).andExpect(jsonPath("$.points.length()").value(15))
            .andExpect(jsonPath("$.incidents").isNotEmpty());
        mvc.perform(get("/api/panel")).andExpect(jsonPath("$.summary.total").value(0));
    }
    @Test void percentile(){
        var data=IntStream.rangeClosed(1,20).mapToObj(i->new Sample(null,"api","/",200,i,"",i)).toList();
        assertEquals(19,Metrics.summary(data).p95());
        assertEquals(0,Metrics.summary(List.of()).p95());
    }
    @Test void oldRecordsExcluded() throws Exception {
        send(UUID.randomUUID(),500,201);
        db.update("UPDATE samples SET received=?",System.currentTimeMillis()-1800000);
        mvc.perform(get("/api/panel?minutes=15")).andExpect(jsonPath("$.summary.total").value(0));
        mvc.perform(get("/api/panel?minutes=60")).andExpect(jsonPath("$.summary.total").value(1));
    }
}
