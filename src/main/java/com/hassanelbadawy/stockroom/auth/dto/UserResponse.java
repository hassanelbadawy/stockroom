package com.hassanelbadawy.stockroom.auth.dto;

import java.time.Instant;

import com.hassanelbadawy.stockroom.auth.Role;
import com.hassanelbadawy.stockroom.auth.User;

public record UserResponse(Long id, String email, String displayName, Role role, Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole(),
                user.getCreatedAt());
    }
}
