package com.payflow.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.payflow.dto.request.AuthRequests.*;
import com.payflow.dto.response.AuthResponse;
import com.payflow.entity.*;
import com.payflow.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Collections;
import java.util.HexFormat;

@Service
public class AuthService {
    private final UserAccountRepository users;
    private final EmailVerificationOtpRepository otps;
    private final PasswordResetTokenRepository resets;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailService emailService;
    private final SecureRandom random = new SecureRandom();
    private final String googleClientId;

    public AuthService(UserAccountRepository users, EmailVerificationOtpRepository otps, PasswordResetTokenRepository resets,
                       PasswordEncoder passwordEncoder, JwtService jwtService, EmailService emailService,
                       @Value("${google.client-id:${GOOGLE_CLIENT_ID:}}") String googleClientId) {
        this.users=users; this.otps=otps; this.resets=resets; this.passwordEncoder=passwordEncoder;
        this.jwtService=jwtService; this.emailService=emailService; this.googleClientId=googleClientId;
    }

    private String normalizeEmail(String email){ return email == null ? "" : email.trim().toLowerCase(); }
    private void validatePassword(String password){
        if(password==null || password.length()<8 || !password.matches(".*[a-z].*") || !password.matches(".*[A-Z].*") || !password.matches(".*\\d.*"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password must be at least 8 characters and include uppercase, lowercase, and a number");
    }
    private String sha256(String value){
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch(Exception e){ throw new IllegalStateException("Hashing unavailable",e); }
    }
    private String otp(){ return String.format("%06d", random.nextInt(1_000_000)); }
    private String resetToken(){ byte[] b=new byte[32]; random.nextBytes(b); return HexFormat.of().formatHex(b); }

    @Transactional
    public AuthResponse register(RegisterRequest request){
        String email=normalizeEmail(request.email());
        if(!request.password().equals(request.confirmPassword())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Passwords do not match");
        validatePassword(request.password());
        if(users.existsByEmail(email)) throw new ResponseStatusException(HttpStatus.CONFLICT,"An account with this email already exists");
        UserAccount user=new UserAccount(); user.setName(request.name().trim()); user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password())); user.setAuthProvider("LOCAL"); user.setEmailVerified(false);
        users.save(user); createAndSendOtp(user);
        return new AuthResponse(null,new AuthResponse.UserResponse(user),"Registration successful. Verify your email to continue.");
    }

    @Transactional
    public void createAndSendOtp(UserAccount user){
        String code=otp(); EmailVerificationOtp record=new EmailVerificationOtp(); record.setUser(user); record.setOtpHash(sha256(code));
        record.setExpiresAt(Instant.now().plusSeconds(300)); record.setResendAvailableAt(Instant.now().plusSeconds(60)); record.setUsed(false); otps.save(record);
        emailService.send(user.getEmail(),"Verify your PayFlow email","Your PayFlow verification code is: "+code+"\nIt expires in 5 minutes.");
    }

    @Transactional
    public AuthResponse verifyEmail(VerifyEmailRequest request){
        String email=normalizeEmail(request.email());
        UserAccount user=users.findByEmail(email).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid verification code"));
        if(user.isEmailVerified()) return new AuthResponse(null,new AuthResponse.UserResponse(user),"Email is already verified");
        EmailVerificationOtp record=otps.findTopByUserAndUsedFalseOrderByCreatedAtDesc(user).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid or expired verification code"));
        if(record.getExpiresAt().isBefore(Instant.now())) { record.setUsed(true); otps.save(record); throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Verification code expired"); }
        if(record.getAttempts()>=record.getMaxAttempts()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Too many verification attempts");
        record.setAttempts(record.getAttempts()+1);
        if(!record.getOtpHash().equals(sha256(request.otp()))){ otps.save(record); throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid verification code"); }
        record.setUsed(true); otps.save(record); user.setEmailVerified(true); users.save(user);
        return new AuthResponse(null,new AuthResponse.UserResponse(user),"Email verified successfully");
    }

    @Transactional
    public AuthResponse resendOtp(ResendOtpRequest request){
        String email=normalizeEmail(request.email());
        UserAccount user=users.findByEmail(email).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unable to resend verification code"));
        if(user.isEmailVerified()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Email is already verified");
        otps.findTopByUserAndUsedFalseOrderByCreatedAtDesc(user).ifPresent(record -> {
            if(record.getResendAvailableAt().isAfter(Instant.now())) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Please wait before requesting another code");
        });
        createAndSendOtp(user);
        return new AuthResponse(null,new AuthResponse.UserResponse(user),"A new verification code was sent");
    }

    @Transactional
    public AuthResponse login(LoginRequest request){
        UserAccount user=users.findByEmail(normalizeEmail(request.email())).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid email or password"));
        if(!"LOCAL".equals(user.getAuthProvider()) || user.getPasswordHash()==null || !passwordEncoder.matches(request.password(),user.getPasswordHash()))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid email or password");
        if(!user.isEmailVerified()) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Email verification required");
        return new AuthResponse(jwtService.generateToken(user),user);
    }

    @Transactional
    public AuthResponse googleLogin(GoogleLoginRequest request){
        if(googleClientId==null || googleClientId.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Google login is not configured");
        try{
            GoogleIdTokenVerifier verifier=new GoogleIdTokenVerifier.Builder(new NetHttpTransport(),GsonFactory.getDefaultInstance())
                .setAudience(Collections.singletonList(googleClientId)).build();
            GoogleIdToken idToken=verifier.verify(request.credential());
            if(idToken==null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid Google credential");
            GoogleIdToken.Payload payload=idToken.getPayload();
            if(!"accounts.google.com".equals(payload.getIssuer()) && !"https://accounts.google.com".equals(payload.getIssuer())) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid Google credential");
            Boolean verified=payload.getEmailVerified();
            if(verified==null || !verified) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Google email is not verified");
            String email=normalizeEmail(payload.getEmail()); String subject=payload.getSubject();
            UserAccount user=users.findByGoogleSubject(subject).or(() -> users.findByEmail(email)).orElseGet(UserAccount::new);
            if(user.getId()==null){ user.setName(payload.get("name") instanceof String n ? n : "PayFlow User"); user.setPasswordHash(null); }
            user.setEmail(email); user.setGoogleSubject(subject); user.setAuthProvider(user.getPasswordHash()==null ? "GOOGLE" : "LOCAL"); user.setEmailVerified(true); users.save(user);
            return new AuthResponse(jwtService.generateToken(user),user);
        } catch(ResponseStatusException e){ throw e; }
        catch(Exception e){ throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid Google credential",e); }
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequest request){
        users.findByEmail(normalizeEmail(request.email())).ifPresent(user -> {
            if(user.getPasswordHash()==null) return;
            if(resets.findTopByUserAndUsedFalseOrderByCreatedAtDesc(user).map(record -> record.getCreatedAt().isAfter(Instant.now().minusSeconds(60))).orElse(false)) return;
            String token=resetToken(); PasswordResetToken record=new PasswordResetToken(); record.setUser(user); record.setTokenHash(sha256(token));
            record.setExpiresAt(Instant.now().plusSeconds(900)); record.setUsed(false); resets.save(record);
            emailService.send(user.getEmail(),"Reset your PayFlow password","Use this reset token: "+token+"\nIt expires in 15 minutes.");
        });
    }

    @Transactional
    public AuthResponse resetPassword(com.payflow.dto.request.AuthRequests.ResetPasswordRequest request){
        if(!request.newPassword().equals(request.confirmPassword())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Passwords do not match");
        validatePassword(request.newPassword());
        String hash=sha256(request.token());
        PasswordResetToken record=resets.findByTokenHashAndUsedFalse(hash).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid or expired reset token"));
        if(record.getExpiresAt().isBefore(Instant.now())) { record.setUsed(true); resets.save(record); throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Reset token expired"); }
        UserAccount user=record.getUser(); if(!user.isEmailVerified()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Email verification is required");
        user.setPasswordHash(passwordEncoder.encode(request.newPassword())); user.setPasswordChangedAt(Instant.now()); user.setAuthProvider("LOCAL"); users.save(user);
        record.setUsed(true); resets.save(record);
        return new AuthResponse(null,new AuthResponse.UserResponse(user),"Password reset successfully");
    }
}
