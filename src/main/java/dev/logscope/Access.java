package dev.logscope;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.*;
import com.nimbusds.jwt.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
class Access extends OncePerRequestFilter {
    private final String password;
    private final byte[] secret=new byte[32];
    Access(@Value("${scope.password:}") String password){
        this.password=password;
        new java.security.SecureRandom().nextBytes(secret);
    }
    boolean valid(String token) {
        try {
            var jwt=SignedJWT.parse(token);
            return JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) &&
                jwt.verify(new MACVerifier(secret)) && "logscope".equals(jwt.getJWTClaimsSet().getIssuer())
                && jwt.getJWTClaimsSet().getExpirationTime().after(new Date());
        }catch(Exception ex){return false;}
    }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws IOException,ServletException {
        String path=req.getServletPath();
        if(password.isBlank() || !(path.startsWith("/api/")||path.startsWith("/actuator")||path.equals("/updates"))){
            chain.doFilter(req,res);return;
        }
        String supplied=req.getHeader("X-Scope-Key");
        if(supplied!=null && MessageDigest.isEqual(password.getBytes(StandardCharsets.UTF_8),supplied.getBytes(StandardCharsets.UTF_8))){
            if(path.equals("/api/login") && "POST".equals(req.getMethod())){
                try {
                    var jwt=new SignedJWT(new JWSHeader(JWSAlgorithm.HS256),new JWTClaimsSet.Builder()
                        .subject("operator").issuer("logscope").expirationTime(new Date(System.currentTimeMillis()+3600000)).build());
                    jwt.sign(new MACSigner(secret));
                    res.addHeader("Set-Cookie","scope="+jwt.serialize()+"; HttpOnly; SameSite=Strict; Path=/; Max-Age=3600"+(req.isSecure()?"; Secure":""));
                    res.setStatus(204);return;
                }catch(JOSEException ex){throw new ServletException(ex);}
            }
            if(path.equals("/api/events")||path.equals("/actuator/prometheus")){chain.doFilter(req,res);return;}
        }
        if(req.getCookies()!=null)for(Cookie cookie:req.getCookies()){
            if(cookie.getName().equals("scope")&&valid(cookie.getValue())){chain.doFilter(req,res);return;}
        }
        res.setStatus(401);
    }
}
