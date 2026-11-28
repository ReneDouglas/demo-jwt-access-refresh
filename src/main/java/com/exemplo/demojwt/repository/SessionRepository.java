package com.exemplo.demojwt.repository;

import com.exemplo.demojwt.entity.Session;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface SessionRepository extends JpaRepository<Session, Long> {

    Optional<Session> findByRefreshToken(String refreshToken);

    // DELETE FROM sessions WHERE expires_at < ?  (devolve quantas linhas apagou)
    long deleteByExpiresAtBefore(Instant instant);
}
