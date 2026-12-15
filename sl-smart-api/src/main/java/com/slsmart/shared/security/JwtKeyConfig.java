package com.slsmart.shared.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import com.slsmart.shared.config.SlSmartProperties;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Chave HMAC-SHA256 usada para assinar e validar access tokens. O segredo vem exclusivamente
 * de configuração externa ({@code SLSMART_JWT_SECRET}).
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
public class JwtKeyConfig {

    static final int MIN_SECRET_BYTES = 32;
    static final String HMAC_ALGORITHM = "HmacSHA256";

    @Bean
    public SecretKey jwtSigningKey(SlSmartProperties properties) {
        return resolveKey(properties.security().jwt());
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtSigningKey, SlSmartProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.security().jwt().issuer()),
                JwtKeyConfig::validatePrincipalClaims));
        return decoder;
    }

    /** Rejeita tokens assinados cujas claims de identidade estejam ausentes ou inconsistentes. */
    static OAuth2TokenValidatorResult validatePrincipalClaims(Jwt jwt) {
        try {
            AuthenticatedPrincipal.from(jwt);
            return OAuth2TokenValidatorResult.success();
        } catch (RuntimeException ex) {
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Claims de identidade inválidas.", null));
        }
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(jwtSigningKey));
    }

    static SecretKey resolveKey(SlSmartProperties.Jwt jwt) {
        String secret = jwt.secret();
        if (secret == null || secret.isBlank()) {
            if (!jwt.allowEphemeralSecret()) {
                throw new IllegalStateException(
                        "SLSMART_JWT_SECRET não configurado. Gere um valor com: openssl rand -base64 64");
            }
            log.warn("SLSMART_JWT_SECRET ausente: usando chave efêmera em memória. "
                    + "Tokens serão invalidados a cada reinício. Não use este modo fora do desenvolvimento.");
            byte[] random = new byte[64];
            new SecureRandom().nextBytes(random);
            return new SecretKeySpec(random, HMAC_ALGORITHM);
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(secret.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("SLSMART_JWT_SECRET deve estar codificado em Base64.", ex);
        }
        if (decoded.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "SLSMART_JWT_SECRET deve ter no mínimo " + MIN_SECRET_BYTES + " bytes após decodificação.");
        }
        return new SecretKeySpec(decoded, HMAC_ALGORITHM);
    }
}
