package com.payflow.service;
import com.payflow.entity.UserAccount;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {
    private final SecretKey key;
    private final long expirationMinutes;
    public JwtService(@Value("${JWT_SECRET:}") String secret,
                      @Value("${JWT_EXPIRATION_MINUTES:60}") long expirationMinutes){
        if(secret==null || secret.strip().length()<32) throw new IllegalStateException("JWT_SECRET must be set to at least 32 characters");
        this.key=Keys.hmacShaKeyFor(secret.strip().getBytes(StandardCharsets.UTF_8));
        this.expirationMinutes=expirationMinutes;
    }
    public String generateToken(UserAccount user){
        Instant now=Instant.now();
        return Jwts.builder().subject(user.getId().toString()).claim("email",user.getEmail()).claim("name",user.getName())
            .claim("authProvider",user.getAuthProvider()).claim("emailVerified",user.isEmailVerified())
            .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(expirationMinutes*60))).signWith(key).compact();
    }
    public Jws<Claims> parse(String token){ return Jwts.parser().verifyWith(key).build().parseSignedClaims(token); }
}
