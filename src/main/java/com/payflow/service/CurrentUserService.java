package com.payflow.service;

import com.payflow.entity.UserAccount;
import com.payflow.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

@Service
public class CurrentUserService {
    private final UserAccountRepository users;

    public CurrentUserService(UserAccountRepository users) {
        this.users = users;
    }

    public Long requireAuthenticatedSelfId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unauthorized");
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof Long id) {
            return id;
        }
        if (principal instanceof String value) {
            try {
                return Long.valueOf(value);
            } catch (NumberFormatException ignored) {
                return users.findByEmail(value)
                        .map(UserAccount::getId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unauthorized"));
            }
        }

        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unauthorized");
    }

    public Long requireCurrentUserId() {
        Long selfId = requireAuthenticatedSelfId();
        UserAccount self = users.findById(selfId).orElse(null);
        if (self != null && self.getWorkspaceOwnerId() != null) {
            UserAccount owner = users.findById(self.getWorkspaceOwnerId()).orElse(null);
            if (owner != null && isActiveAgencyPlan(owner)) {
                return owner.getId();
            }
        }
        return selfId;
    }

    public Long getCurrentUserIdOrNull() {
        try {
            return requireCurrentUserId();
        } catch (ResponseStatusException ex) {
            return null;
        }
    }

    private boolean isActiveAgencyPlan(UserAccount user) {
        if (user == null || user.getPlanType() == null) return false;
        if (!"AGENCY".equalsIgnoreCase(user.getPlanType().trim())) return false;
        return user.getPlanExpiresAt() == null || user.getPlanExpiresAt().isAfter(Instant.now());
    }
}