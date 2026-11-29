package com.payflow.entity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="password_reset_tokens")
public class PasswordResetToken {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="user_id") private UserAccount user;
    @Column(name="token_hash", nullable=false, length=64) private String tokenHash;
    @Column(name="expires_at", nullable=false) private Instant expiresAt;
    private boolean used;
    @Column(name="created_at", nullable=false) private Instant createdAt=Instant.now();
    public Long getId(){return id;} public void setId(Long id){this.id=id;}
    public UserAccount getUser(){return user;} public void setUser(UserAccount user){this.user=user;}
    public String getTokenHash(){return tokenHash;} public void setTokenHash(String tokenHash){this.tokenHash=tokenHash;}
    public Instant getExpiresAt(){return expiresAt;} public void setExpiresAt(Instant expiresAt){this.expiresAt=expiresAt;}
    public boolean isUsed(){return used;} public void setUsed(boolean used){this.used=used;}
    public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant createdAt){this.createdAt=createdAt;}
}
