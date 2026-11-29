package com.payflow.dto.request;
import jakarta.validation.constraints.*;

public class AuthRequests {
    public record RegisterRequest(@NotBlank String name, @NotBlank @Email String email, @NotBlank String password, @NotBlank String confirmPassword) {}
    public record VerifyEmailRequest(@NotBlank @Email String email, @Pattern(regexp="\\d{6}") String otp) {}
    public record ResendOtpRequest(@NotBlank @Email String email) {}
    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
    public record GoogleLoginRequest(@NotBlank String credential) {}
    public record ForgotPasswordRequest(@NotBlank @Email String email) {}
    public record ResetPasswordRequest(@NotBlank String token, @NotBlank String newPassword, @NotBlank String confirmPassword) {}
}
