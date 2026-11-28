package com.exemplo.demojwt.controller;

import com.exemplo.demojwt.dto.UserRequest;
import com.exemplo.demojwt.dto.UserResponse;
import com.exemplo.demojwt.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    // Qualquer usuario logado. O username vem da claim "sub" do access token.
    @GetMapping("/me")
    public UserResponse me(Authentication authentication) {
        return UserResponse.from(userService.findByUsername(authentication.getName()));
    }

    // Apenas ADMIN (regra no SecurityConfig)
    @GetMapping("/users")
    public List<UserResponse> list() {
        return userService.findAll().stream().map(UserResponse::from).toList();
    }

    // Apenas ADMIN (regra no SecurityConfig)
    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@RequestBody UserRequest request) {
        return UserResponse.from(userService.create(request));
    }
}
