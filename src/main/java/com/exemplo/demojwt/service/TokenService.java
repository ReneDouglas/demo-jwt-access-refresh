package com.exemplo.demojwt.service;

import com.exemplo.demojwt.dto.TokenResponse;
import com.exemplo.demojwt.entity.Session;
import com.exemplo.demojwt.entity.User;
import com.exemplo.demojwt.repository.SessionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

// Cria o access token (JWT) e o refresh token (guardado na tabela sessions).
@Service
public class TokenService {

    public static final String REFRESH_COOKIE = "refresh_token";

    @Value("${jwt.access-token.expiration}")
    private Duration accessTokenExpiration;

    @Value("${jwt.refresh-token.expiration}")
    private Duration refreshTokenExpiration;

    @Value("${jwt.refresh-token.cookie-secure}")
    private boolean cookieSecure;

    private final JwtEncoder jwtEncoder;
    private final SessionRepository sessionRepository;

    public TokenService(JwtEncoder jwtEncoder, SessionRepository sessionRepository) {
        this.jwtEncoder = jwtEncoder;
        this.sessionRepository = sessionRepository;
    }

    // ---------- Access token: JWT de curta duracao, vai no corpo da resposta ----------

    public TokenResponse createAccessToken(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getUsername())                  // "sub": "maria"
                .issuedAt(now)                                // "iat"
                .expiresAt(now.plus(accessTokenExpiration))   // "exp"
                .claim("roles", user.getRoleNames())          // "roles": ["USER"]
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
        return new TokenResponse(token, accessTokenExpiration.toSeconds());
    }

    // ---------- Refresh token: texto aleatorio de longa duracao, vai no cookie ----------

    public Session createSession(User user) {
        String refreshToken = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plus(refreshTokenExpiration);
        return sessionRepository.save(new Session(refreshToken, expiresAt, user));
    }

    // Devolve a sessao do refresh token ou responde 401
    public Session findValidSession(String refreshToken) {
        if (refreshToken == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token ausente");
        }
        Session session = sessionRepository.findByRefreshToken(refreshToken)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token invalido"));
        if (session.getExpiresAt().isBefore(Instant.now())) {
            sessionRepository.delete(session);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token expirado");
        }
        return session;
    }

    public void deleteSession(String refreshToken) {
        if (refreshToken != null) {
            sessionRepository.findByRefreshToken(refreshToken).ifPresent(sessionRepository::delete);
        }
    }

    // ---------- Cookie do refresh token ----------

    public ResponseCookie createRefreshCookie(Session session) {
        return refreshCookie(session.getRefreshToken(), refreshTokenExpiration);
    }

    // Mesmo cookie com validade zero: o navegador apaga
    public ResponseCookie deleteRefreshCookie() {
        return refreshCookie("", Duration.ZERO);
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)        // JavaScript nao consegue ler o cookie
                .secure(cookieSecure)  // so trafega em HTTPS
                .sameSite("Strict")    // nao e enviado em requisicoes vindas de outros sites
                .path("/auth")         // so e enviado para /auth/login, /auth/refresh e /auth/logout
                .maxAge(maxAge)
                .build();
    }
}
