package com.slsmart.identity.service;

import com.slsmart.identity.domain.RefreshToken;
import com.slsmart.identity.domain.RefreshToken.RevocationReason;
import com.slsmart.identity.repository.RefreshTokenRepository;
import com.slsmart.shared.config.SlSmartProperties;
import com.slsmart.shared.security.PrincipalType;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ciclo de vida dos refresh tokens: emissão por família (sessão), rotação a cada uso, detecção de reuso
 * e revogação. O valor do token existe apenas no cookie do cliente; o banco guarda o hash SHA-256.
 * Todas as operações exigem transação aberta pelo chamador (fluxos de autenticação em modo sistema).
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository repository;
    private final SlSmartProperties.RefreshToken properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repository, SlSmartProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties.security().refreshToken();
        this.clock = clock;
    }

    public record IssuedRefreshToken(String value, Instant expiresAt, UUID familyId) {
    }

    /** Resultado da apresentação de um refresh token. */
    public sealed interface RotationOutcome {
        record Rotated(RefreshToken previous, IssuedRefreshToken next) implements RotationOutcome {
        }

        /** Token inexistente, expirado ou revogado por logout/troca de senha. */
        record Invalid() implements RotationOutcome {
        }

        /** Token rotacionado há instantes por requisição concorrente (ex.: outra aba). */
        record Concurrent() implements RotationOutcome {
        }

        /** Token rotacionado apresentado novamente fora da janela de tolerância: família revogada. */
        record Reused(RefreshToken token) implements RotationOutcome {
        }
    }

    public IssuedRefreshToken startSession(PrincipalType type, UUID subjectId, UUID tenantId, ClientInfo client) {
        Instant now = clock.instant();
        return issue(type, subjectId, tenantId, UUID.randomUUID(), now.plus(properties.absoluteTtl()), client, now)
                .issued();
    }

    public RotationOutcome rotate(String rawToken, ClientInfo client) {
        Instant now = clock.instant();
        Optional<RefreshToken> found = repository.findByHashForUpdate(hash(rawToken));
        if (found.isEmpty()) {
            return new RotationOutcome.Invalid();
        }
        RefreshToken token = found.get();
        if (token.isRevoked()) {
            if (token.getRevokedReason() != RevocationReason.ROTATED) {
                return new RotationOutcome.Invalid();
            }
            if (token.getRevokedAt().plus(properties.reuseGracePeriod()).isAfter(now)) {
                return new RotationOutcome.Concurrent();
            }
            repository.revokeFamily(token.getFamilyId(), RevocationReason.REUSE_DETECTED, now);
            return new RotationOutcome.Reused(token);
        }
        if (token.isExpired(now)) {
            return new RotationOutcome.Invalid();
        }
        Issued next = issue(token.getSubjectType(), token.getSubjectId(), token.getTenantId(), token.getFamilyId(),
                token.getFamilyExpiresAt(), client, now);
        token.markRotated(next.entity().getId(), now);
        return new RotationOutcome.Rotated(token, next.issued());
    }

    /** Revoga a sessão (família) do token informado, se existir. */
    public Optional<RefreshToken> revokeSessionOf(String rawToken, RevocationReason reason) {
        Optional<RefreshToken> token = repository.findByTokenHash(hash(rawToken));
        token.ifPresent(t -> repository.revokeFamily(t.getFamilyId(), reason, clock.instant()));
        return token;
    }

    public void revokeFamily(UUID familyId, RevocationReason reason) {
        repository.revokeFamily(familyId, reason, clock.instant());
    }

    public void revokeAll(PrincipalType type, UUID subjectId, RevocationReason reason) {
        repository.revokeAllForSubject(type, subjectId, reason, clock.instant());
    }

    private record Issued(RefreshToken entity, IssuedRefreshToken issued) {
    }

    @SuppressWarnings("java:S107")
    private Issued issue(PrincipalType type, UUID subjectId, UUID tenantId, UUID familyId, Instant familyExpiresAt,
                         ClientInfo client, Instant now) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = now.plus(properties.ttl());
        if (expiresAt.isAfter(familyExpiresAt)) {
            expiresAt = familyExpiresAt;
        }
        RefreshToken entity = repository.save(new RefreshToken(type, subjectId, tenantId, familyId, hash(raw), now,
                expiresAt, familyExpiresAt, client.userAgent(), client.ipAddress()));
        return new Issued(entity, new IssuedRefreshToken(raw, expiresAt, familyId));
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponível.", ex);
        }
    }
}
