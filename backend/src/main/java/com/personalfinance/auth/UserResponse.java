package com.personalfinance.auth;

import java.util.UUID;

import com.personalfinance.user.User;

public record UserResponse(UUID id, String name, String email) {

    static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail());
    }
}
