package com.exemplo.demojwt.controller;

import com.exemplo.demojwt.dto.LoginRequest;
import com.exemplo.demojwt.dto.TokenResponse;
import com.exemplo.demojwt.entity.Session;
import com.exemplo.demojwt.entity.User;
import com.exemplo.demojwt.service.TokenService;
import com.exemplo.demojwt.service.UserService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

// Endpoints publicos (liberados no SecurityConfig)
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UserService userService;
    private final TokenService tokenService;

    public AuthController(AuthenticationManager authenticationManager, UserService userService,
                          TokenService tokenService) {
        this.authenticationManager = authenticationManager;
        this.userService = userService;
        this.tokenService = tokenService;
    }

    // Confere usuario e senha. Devolve o access token no corpo e o refresh token no cookie.
    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@RequestBody LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        } catch (AuthenticationException e) {
            // Mesma mensagem para usuario inexistente e senha errada (nao da pistas)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario ou senha invalidos");
        }

        User user = userService.findByUsername(request.username());
        Session session = tokenService.createSession(user);

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, tokenService.createRefreshCookie(session).toString())
                .body(tokenService.createAccessToken(user));
    }

    // Troca um refresh token valido (cookie) por um novo access token. Expirado ou invalido: 401.
    @PostMapping("/refresh")
    public TokenResponse refresh(
            @CookieValue(name = TokenService.REFRESH_COOKIE, required = false) String refreshToken) {
        Session session = tokenService.findValidSession(refreshToken);
        return tokenService.createAccessToken(session.getUser());
    }

    // Apaga a sessao do banco e o cookie do navegador.
    // O access token ja emitido continua valido ate expirar (no maximo 15 min).
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = TokenService.REFRESH_COOKIE, required = false) String refreshToken) {
        tokenService.deleteSession(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, tokenService.deleteRefreshCookie().toString())
                .build();
    }
}
