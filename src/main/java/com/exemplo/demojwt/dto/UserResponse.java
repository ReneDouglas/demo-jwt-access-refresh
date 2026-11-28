package com.exemplo.demojwt.dto;

import com.exemplo.demojwt.entity.User;

import java.util.List;

// O que a API devolve sobre um usuario (sem a senha)
public record UserResponse(Long id, String username, List<String> roles) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getRoleNames());
    }
}
