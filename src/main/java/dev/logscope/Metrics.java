package dev.logscope;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

record Sample(UUID id,String service,String route,int status,int ms,String detail,long time) {
    boolean failed(){return status>=500;}
}
record Group(String service,String route,int status) {}
record Incident(Group key,int count,long last,String detail) {}
record Summary(int total,int errors,int p95,double rate) {}
record Point(long time,int total,int errors) {}
record Panel(Summary summary, List<String> alerts,List<Point> points,List<Incident> incidents,List<Sample> recent,List<String> services) {}

class Metrics {
    static Summary summary(List<Sample> events){
        int[] latency=events.stream().mapToInt(Sample::ms).sorted().toArray();
        int n=latency.length;
        int errors=(int)events.stream().filter(Sample::failed).count();
        return new Summary(n,errors,n==0?0:latency[(int)Math.ceil(.95*n)-1],
                n==0?0:100.0*errors/n);
    }

    // The input is ordered by most recent receipt first.
    static Panel panel(List<Sample> events,long start,int minutes,List<String> services){
        int[] counts=new int[minutes], errors=new int[minutes];
        for(var event:events){
            int index=(int)((event.time()-start)/60000);
            counts[index]++;
            if(event.failed()) errors[index]++;
        }
        var series=IntStream.range(0,minutes)
            .mapToObj(i->new Point(start+i*60000L,counts[i],errors[i])).toList();
        var groups=events.stream().filter(Sample::failed)
            .collect(Collectors.groupingBy(e->new Group(e.service(),e.route(),e.status())));
        var incidents=groups.entrySet().stream().map(g->{
            var last=g.getValue().getFirst();
            return new Incident(g.getKey(),g.getValue().size(),last.time(),last.detail());
        }).sorted(Comparator.comparingInt(Incident::count).thenComparingLong(Incident::last).reversed()).toList();
        return new Panel(summary(events),alerts(series),series,incidents,events.stream().limit(100).toList(),services);
    }

    static List<String> alerts(List<Point> series){
        List<String> result=new ArrayList<>();
        for(int i=5;i<series.size();i++){
            var base=series.subList(i-5,i);
            int total=base.stream().mapToInt(Point::total).sum();
            int errors=base.stream().mapToInt(Point::errors).sum();
            var p=series.get(i);
            if(total>=25 && p.total()>=10 && p.errors()>=3 &&
                (double)p.errors()/p.total() >= (double)errors/total+0.10)
                result.add((series.size()-i-1)+" dk önce · "+p.total()+" istekte "+p.errors()+" sunucu hatası");
        }
        return result.reversed();
    }
    static List<Sample> examples(long now,int minutes){
        String[] names={"checkout","catalog","identity","notify"};
        String[] paths={"/api/payments","/api/products","/api/session","/api/mail"};
        String[] messages={"Banka yanıt süresi aşıldı","Ürün dizinine ulaşılamadı","Oturum servisi beklemede","Gönderim kuyruğu dolu"};
        int[] codes={504,503,502,500};
        return IntStream.range(0,minutes*60).filter(i->i%60<34+19*Math.sin(i/155.0))
            .mapToObj(i->{
                int k=i%4;
                boolean fail=(i%73==0)||(i>180 && i<360 && k==0 && i%3!=0);
                return new Sample(new UUID(0,i),names[k],paths[k],fail?codes[k]:200,
                    fail?800+i%800:30+(i*31)%200,fail?messages[k]:"İstek tamamlandı",now-i*1000L);
            }).toList();
    }
}
