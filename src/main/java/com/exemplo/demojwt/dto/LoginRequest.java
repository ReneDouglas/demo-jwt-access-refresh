package com.exemplo.demojwt.dto;

// {"username": "maria", "password": "123"}
public record LoginRequest(String username, String password) {
}
