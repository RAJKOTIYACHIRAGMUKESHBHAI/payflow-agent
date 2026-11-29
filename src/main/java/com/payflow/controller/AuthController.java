package com.payflow.controller;
import com.payflow.dto.request.AuthRequests.*;
import com.payflow.dto.response.AuthResponse;
import com.payflow.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth){this.auth=auth;}

    @PostMapping("/register") public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request){ return ResponseEntity.ok(auth.register(request)); }
    @PostMapping("/verify-email") public ResponseEntity<AuthResponse> verifyEmail(@Valid @RequestBody VerifyEmailRequest request){ return ResponseEntity.ok(auth.verifyEmail(request)); }
    @PostMapping("/resend-otp") public ResponseEntity<AuthResponse> resendOtp(@Valid @RequestBody ResendOtpRequest request){ return ResponseEntity.ok(auth.resendOtp(request)); }
    @PostMapping("/login") public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request){ return ResponseEntity.ok(auth.login(request)); }
    @PostMapping("/google") public ResponseEntity<AuthResponse> google(@Valid @RequestBody GoogleLoginRequest request){ return ResponseEntity.ok(auth.googleLogin(request)); }
    @PostMapping("/forgot-password") public ResponseEntity<AuthResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request){ auth.forgotPassword(request); return ResponseEntity.ok(new AuthResponse(null,null,"If an account exists, reset instructions have been sent")); }
    @PostMapping("/reset-password") public ResponseEntity<AuthResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request){ return ResponseEntity.ok(auth.resetPassword(request)); }
}
