package com.payflow.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "users")
public class UserAccount {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable=false, length=120) private String name;
    @Column(nullable=false, unique=true) private String email;
    @Column(name="password_hash") private String passwordHash;
    @Column(name="auth_provider", nullable=false, length=20) private String authProvider = "LOCAL";
    @Column(name="google_subject", unique=true) private String googleSubject;
    @Column(name="email_verified", nullable=false) private boolean emailVerified;
    @Column(name="password_changed_at") private Instant passwordChangedAt;
    @Column(name="plan_type", nullable=false, length=20) private String planType = "FREE";
    @Column(name="plan_expires_at") private Instant planExpiresAt;
    @Column(name="ai_commands_used", nullable=false) private int aiCommandsUsed = 0;
    @Column(name="usage_month", length=7) private String usageMonth;
    @Column(name="workspace_owner_id") private Long workspaceOwnerId;
    @Column(name="workspace_role", length=20) private String workspaceRole = "OWNER";
    @Column(name="created_at", nullable=false, updatable=false) private Instant createdAt = Instant.now();
    @Column(name="updated_at", nullable=false) private Instant updatedAt = Instant.now();

    public Long getId(){return id;} public void setId(Long id){this.id=id;}
    public String getName(){return name;} public void setName(String name){this.name=name;}
    public String getEmail(){return email;} public void setEmail(String email){this.email=email;}
    public String getPasswordHash(){return passwordHash;} public void setPasswordHash(String passwordHash){this.passwordHash=passwordHash;}
    public String getAuthProvider(){return authProvider;} public void setAuthProvider(String authProvider){this.authProvider=authProvider;}
    public String getGoogleSubject(){return googleSubject;} public void setGoogleSubject(String googleSubject){this.googleSubject=googleSubject;}
    public boolean isEmailVerified(){return emailVerified;} public void setEmailVerified(boolean emailVerified){this.emailVerified=emailVerified;}
    public Instant getPasswordChangedAt(){return passwordChangedAt;} public void setPasswordChangedAt(Instant passwordChangedAt){this.passwordChangedAt=passwordChangedAt;}
    public String getPlanType(){return planType;} public void setPlanType(String planType){this.planType=planType;}
    public Instant getPlanExpiresAt(){return planExpiresAt;} public void setPlanExpiresAt(Instant planExpiresAt){this.planExpiresAt=planExpiresAt;}
    public int getAiCommandsUsed(){return aiCommandsUsed;} public void setAiCommandsUsed(int aiCommandsUsed){this.aiCommandsUsed=aiCommandsUsed;}
    public String getUsageMonth(){return usageMonth;} public void setUsageMonth(String usageMonth){this.usageMonth=usageMonth;}
    public Long getWorkspaceOwnerId(){return workspaceOwnerId;} public void setWorkspaceOwnerId(Long workspaceOwnerId){this.workspaceOwnerId=workspaceOwnerId;}
    public String getWorkspaceRole(){return workspaceRole;} public void setWorkspaceRole(String workspaceRole){this.workspaceRole=workspaceRole;}
    public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant createdAt){this.createdAt=createdAt;}
    public Instant getUpdatedAt(){return updatedAt;} public void setUpdatedAt(Instant updatedAt){this.updatedAt=updatedAt;}
}