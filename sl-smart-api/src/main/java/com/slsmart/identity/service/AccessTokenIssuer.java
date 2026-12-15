package com.slsmart.identity.service;

import com.slsmart.shared.config.SlSmartProperties;
import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.TokenClaims;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** Emite access tokens de curta duração contendo apenas identificadores e autorizações. */
@Component
public class AccessTokenIssuer {

    private final JwtEncoder encoder;
    private final SlSmartProperties.Jwt properties;
    private final Clock clock;

    public AccessTokenIssuer(JwtEncoder encoder, SlSmartProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties.security().jwt();
        this.clock = clock;
    }

    public record IssuedAccessToken(String value, Instant expiresAt, long expiresInSeconds) {
    }

    public IssuedAccessToken issue(AuthenticatedPrincipal principal) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.accessTokenTtl());
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(principal.subjectId().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(TokenClaims.PRINCIPAL_TYPE, principal.type().name())
                .claim(TokenClaims.ROLES, principal.roles().stream().sorted().toList())
                .claim(TokenClaims.PERMISSIONS, principal.permissions().stream().sorted().toList())
                .claim(TokenClaims.STORE_IDS, principal.storeIds().stream().map(UUID::toString).sorted().toList());
        if (principal.tenantId() != null) {
            claims.claim(TokenClaims.TENANT_ID, principal.tenantId().toString());
        }
        if (principal.passwordChangeRequired()) {
            claims.claim(TokenClaims.PASSWORD_CHANGE_REQUIRED, true);
        }
        String value = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                claims.build())).getTokenValue();
        return new IssuedAccessToken(value, expiresAt, properties.accessTokenTtl().toSeconds());
    }
}
