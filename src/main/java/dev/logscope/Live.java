package dev.logscope;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Configuration
@EnableWebSocket
class Live extends TextWebSocketHandler implements WebSocketConfigurer {
    private final Set<WebSocketSession> sessions=ConcurrentHashMap.newKeySet();
    public void registerWebSocketHandlers(WebSocketHandlerRegistry r){r.addHandler(this,"/updates");}
    public void afterConnectionEstablished(WebSocketSession s){sessions.add(s);}
    public void afterConnectionClosed(WebSocketSession s,CloseStatus status){sessions.remove(s);}
    void notifyPanels(){
        for(var s:sessions)try{
            synchronized(s){if(s.isOpen())s.sendMessage(new TextMessage("refresh"));}
        }catch(Exception ex){sessions.remove(s);}
    }
}
