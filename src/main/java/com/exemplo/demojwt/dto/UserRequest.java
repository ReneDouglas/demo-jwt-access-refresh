package com.exemplo.demojwt.dto;

import java.util.List;

// {"username": "joao", "password": "123", "roles": ["USER"]}
public record UserRequest(String username, String password, List<String> roles) {
}
