package com.payflow.entity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="email_verification_otps")
public class EmailVerificationOtp {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="user_id") private UserAccount user;
    @Column(name="otp_hash", nullable=false, length=64) private String otpHash;
    @Column(name="expires_at", nullable=false) private Instant expiresAt;
    private int attempts;
    @Column(name="max_attempts", nullable=false) private int maxAttempts=5;
    private boolean used;
    @Column(name="resend_available_at", nullable=false) private Instant resendAvailableAt;
    @Column(name="created_at", nullable=false) private Instant createdAt=Instant.now();
    public Long getId(){return id;} public void setId(Long id){this.id=id;}
    public UserAccount getUser(){return user;} public void setUser(UserAccount user){this.user=user;}
    public String getOtpHash(){return otpHash;} public void setOtpHash(String otpHash){this.otpHash=otpHash;}
    public Instant getExpiresAt(){return expiresAt;} public void setExpiresAt(Instant expiresAt){this.expiresAt=expiresAt;}
    public int getAttempts(){return attempts;} public void setAttempts(int attempts){this.attempts=attempts;}
    public int getMaxAttempts(){return maxAttempts;} public void setMaxAttempts(int maxAttempts){this.maxAttempts=maxAttempts;}
    public boolean isUsed(){return used;} public void setUsed(boolean used){this.used=used;}
    public Instant getResendAvailableAt(){return resendAvailableAt;} public void setResendAvailableAt(Instant resendAvailableAt){this.resendAvailableAt=resendAvailableAt;}
    public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant createdAt){this.createdAt=createdAt;}
}
