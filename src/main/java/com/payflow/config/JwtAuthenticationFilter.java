package com.payflow.config;
import com.payflow.entity.UserAccount;
import com.payflow.repository.UserAccountRepository;
import com.payflow.service.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwt; private final UserAccountRepository users;
    public JwtAuthenticationFilter(JwtService jwt,UserAccountRepository users){this.jwt=jwt;this.users=users;}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException{
        String header=request.getHeader("Authorization");
        if(header!=null && header.startsWith("Bearer ")){
            try{
                Jws<Claims> parsed=jwt.parse(header.substring(7)); Long id=Long.valueOf(parsed.getPayload().getSubject());
                UserAccount user=users.findById(id).orElse(null);
                boolean issuedAfterPasswordChange = parsed.getPayload().getIssuedAt()!=null
                    && (user!=null && (user.getPasswordChangedAt()==null
                        || !parsed.getPayload().getIssuedAt().toInstant().isBefore(user.getPasswordChangedAt())));
                if(user!=null && user.isEmailVerified() && Boolean.TRUE.equals(parsed.getPayload().get("emailVerified")) && issuedAfterPasswordChange){
                    UsernamePasswordAuthenticationToken authentication=new UsernamePasswordAuthenticationToken(user.getId(),null,List.of(new SimpleGrantedAuthority("ROLE_USER")));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            }catch(Exception ignored){ SecurityContextHolder.clearContext(); }
        }
        chain.doFilter(request,response);
    }
}
