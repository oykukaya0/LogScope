package dev.logscope;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;

// One JSON document on stdin. No web container or database is needed on Vercel.
public class Cloud {
    record Query(boolean demo,int minutes,String service,String route,int status,List<Sample> events){}
    public static void main(String[] args) throws Exception {
        var json=new ObjectMapper();
        Query query=json.readValue(System.in,Query.class);
        int minutes=query.minutes();
        if(!Set.of(15,30,60).contains(minutes))throw new IllegalArgumentException();
        long now=System.currentTimeMillis(), start=now-minutes*60000L+1;
        var source=query.demo()?Metrics.examples(now,minutes):query.events().stream()
            .filter(e->e.time()>=start&&e.time()<=now)
            .sorted(Comparator.comparingLong(Sample::time).reversed()).toList();
        var rows=source.stream().filter(e->query.service().isBlank()||query.service().equals(e.service()))
            .filter(e->query.route().isBlank()||query.route().equals(e.route()))
            .filter(e->query.status()==0||query.status()==e.status()).toList();
        json.writeValue(System.out,Metrics.panel(rows,start,minutes,source.stream().map(Sample::service).distinct().sorted().toList()));
    }
}
