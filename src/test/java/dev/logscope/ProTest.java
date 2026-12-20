package dev.logscope;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import static org.junit.jupiter.api.Assertions.*;

class ProTest {
    @Test void sessionRequired() throws Exception {
        var guard=new Access("local-test-token");
        var request=new MockHttpServletRequest("GET","/api/panel");
        request.setServletPath("/api/panel");
        var denied=new MockHttpServletResponse();
        guard.doFilter(request,denied,new MockFilterChain());
        assertEquals(401,denied.getStatus());
        var login=new MockHttpServletRequest("POST","/api/login");
        login.setServletPath("/api/login");
        login.addHeader("X-Scope-Key","local-test-token");
        var response=new MockHttpServletResponse();
        guard.doFilter(login,response,new MockFilterChain());
        assertEquals(204,response.getStatus());
        var token=response.getCookie("scope");
        assertNotNull(token);
        assertTrue(guard.valid(token.getValue()));
        assertFalse(guard.valid(token.getValue()+"bad"));
    }
    @Test void burstDetection(){
        var points=new ArrayList<Point>();
        for(int i=0;i<5;i++)points.add(new Point(i,20,0));
        assertTrue(Metrics.alerts(points).isEmpty());
        points.add(new Point(5,20,5));
        assertEquals(1,Metrics.alerts(points).size());
    }
}
