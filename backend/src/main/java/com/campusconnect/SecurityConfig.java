package com.campusconnect;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.cors.*;

@Configuration
public class SecurityConfig {
 private final ObjectMapper json; private final byte[] secret; private final String origin;
 public record Identity(Long id,String role){}
 public SecurityConfig(ObjectMapper json,@Value("${app.jwt-secret}") String secret,@Value("${app.cors-origin}") String origin){
  this.json=json; this.secret=secret.getBytes(StandardCharsets.UTF_8); this.origin=origin;
  if(this.secret.length<32) throw new IllegalStateException("Set JWT_SECRET to at least 32 random characters.");
 }
 @Bean PasswordEncoder passwordEncoder(){return new BCryptPasswordEncoder();}
 private String b64(byte[] bytes){return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);}
 private byte[] sign(String value) throws Exception {Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret,"HmacSHA256"));return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));}
 public String token(Account a){try{String data=b64("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8))+"."+b64(json.writeValueAsBytes(Map.of("sub",a.id.toString(),"role",a.role,"exp",Instant.now().getEpochSecond()+28800)));return data+"."+b64(sign(data));}catch(Exception e){throw new IllegalStateException(e);}}
 Identity verify(String token)throws Exception{
  String[] p=token.split("\\.");if(p.length!=3||!MessageDigest.isEqual(sign(p[0]+"."+p[1]),Base64.getUrlDecoder().decode(p[2])))throw new IllegalArgumentException();
  var n=json.readTree(Base64.getUrlDecoder().decode(p[1]));String role=n.path("role").asText();
  if(n.path("exp").asLong()<=Instant.now().getEpochSecond()||!Set.of("STUDENT","ADMIN").contains(role))throw new IllegalArgumentException();
  return new Identity(Long.valueOf(n.path("sub").asText()),role);
 }
 @Bean CorsConfigurationSource corsConfigurationSource(){CorsConfiguration c=new CorsConfiguration();c.setAllowedOrigins(List.of(origin));c.setAllowedMethods(List.of("GET","POST","PUT","DELETE","OPTIONS"));c.setAllowedHeaders(List.of("Authorization","Content-Type"));UrlBasedCorsConfigurationSource s=new UrlBasedCorsConfigurationSource();s.registerCorsConfiguration("/api/**",c);return s;}
 @Bean SecurityFilterChain filterChain(HttpSecurity http)throws Exception{
  return http.csrf(c->c.disable()).cors(c->{}).sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
   .authorizeHttpRequests(a->a.requestMatchers("/api/auth/**").permitAll().requestMatchers("/api/admin/**","/api/found-items/**").hasRole("ADMIN").anyRequest().authenticated())
   .exceptionHandling(e->e.authenticationEntryPoint((req,res,x)->{res.setStatus(401);res.setContentType("application/json");res.getWriter().write("{\"message\":\"Please sign in again.\"}");}).accessDeniedHandler((req,res,x)->{res.setStatus(403);res.setContentType("application/json");res.getWriter().write("{\"message\":\"Access denied.\"}");}))
   .addFilterBefore(new OncePerRequestFilter(){
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws java.io.IOException,ServletException{
     String h=req.getHeader("Authorization");
     if(h!=null&&h.startsWith("Bearer "))try{Identity i=verify(h.substring(7));SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(i,null,List.of(new SimpleGrantedAuthority("ROLE_"+i.role()))));}catch(Exception ignored){SecurityContextHolder.clearContext();}
     chain.doFilter(req,res);
    }
   },UsernamePasswordAuthenticationFilter.class).build();
 }
}
