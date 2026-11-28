package com.exemplo.demojwt.job;

import com.exemplo.demojwt.repository.SessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

// Job agendado: o proprio Spring chama o metodo nos horarios da cron, sem nenhuma requisicao HTTP.
//
// Sem este job, a sessao de quem nunca mais voltou (nao fez refresh nem logout) ficaria
// para sempre na tabela sessions, mesmo com o refresh token ja expirado.
//
// Requisitos: @EnableScheduling na DemoJwtApplication e esta classe ser um bean (@Component).
@Component
public class SessionCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(SessionCleanupJob.class);

    private final SessionRepository sessionRepository;

    public SessionCleanupJob(SessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    // A cron vem do application.properties (jwt.refresh-token.cleanup-cron).
    // Formato: segundo minuto hora dia mes dia-da-semana. Ex.: "0 0 3 * * *" = todo dia as 03:00
    @Scheduled(cron = "${jwt.refresh-token.cleanup-cron}")
    @Transactional
    public void deleteExpiredSessions() {
        long deleted = sessionRepository.deleteByExpiresAtBefore(Instant.now());
        log.info("Limpeza de sessoes: {} sessao(oes) expirada(s) apagada(s)", deleted);
    }
}
