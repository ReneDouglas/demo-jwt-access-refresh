package com.exemplo.demojwt.dto;

// {"accessToken": "eyJ...", "expiresIn": 900}  (expiresIn em segundos)
public record TokenResponse(String accessToken, long expiresIn) {
}
