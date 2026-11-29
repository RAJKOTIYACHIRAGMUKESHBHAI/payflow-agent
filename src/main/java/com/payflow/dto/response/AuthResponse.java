package com.payflow.dto.response;
import com.payflow.entity.UserAccount;

public record AuthResponse(String token, UserResponse user, String message) {
    public AuthResponse(String token, UserAccount user) { this(token, new UserResponse(user), null); }
    public record UserResponse(Long id, String name, String email, boolean emailVerified, String authProvider) {
        public UserResponse(UserAccount u) { this(u.getId(), u.getName(), u.getEmail(), u.isEmailVerified(), u.getAuthProvider()); }
    }
}
