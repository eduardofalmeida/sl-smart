package com.slsmart.shared.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "slsmart")
public record SlSmartProperties(
        @Valid @NotNull Security security,
        @Valid @NotNull Cors cors,
        @Valid @NotNull Cache cache,
        @Valid @NotNull Storage storage) {

    public record Security(
            @Valid @NotNull Jwt jwt,
            @Valid @NotNull RefreshToken refreshToken,
            @Valid @NotNull Login login,
            @Valid @NotNull BootstrapAdmin bootstrapAdmin) {
    }

    /**
     * @param secret              chave HMAC codificada em Base64 (mínimo de 256 bits após decodificação)
     * @param allowEphemeralSecret permite gerar uma chave aleatória em memória quando {@code secret} estiver vazio;
     *                            nunca habilitar em produção, pois os tokens deixam de valer a cada reinício
     */
    public record Jwt(
            String secret,
            @NotBlank String issuer,
            @NotNull Duration accessTokenTtl,
            @DefaultValue("false") boolean allowEphemeralSecret) {
    }

    /**
     * @param ttl               validade de cada refresh token (renovada a cada rotação)
     * @param absoluteTtl       validade máxima da sessão (família), independentemente das rotações
     * @param reuseGracePeriod  janela em que o reuso de um token recém-rotacionado é tratado como
     *                          requisição concorrente (outra aba) e não como roubo
     */
    public record RefreshToken(
            @NotNull Duration ttl,
            @NotNull Duration absoluteTtl,
            @NotNull Duration reuseGracePeriod,
            @NotBlank String cookieName,
            @NotBlank String cookiePath,
            @DefaultValue("true") boolean cookieSecure) {
    }

    public record Login(@Min(1) int maxFailedAttempts, @NotNull Duration lockDuration) {
    }

    /** Administrador da plataforma criado na primeira inicialização, se ainda não existir nenhum. */
    public record BootstrapAdmin(String email, String password, String fullName) {

        public boolean configured() {
            return email != null && !email.isBlank() && password != null && !password.isBlank();
        }
    }

    public record Cors(List<String> allowedOrigins) {
        public Cors {
            allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
        }
    }

    public record Cache(@NotNull Duration defaultTtl, @NotBlank String keyPrefix) {
    }

    /**
     * Armazenamento de arquivos compatível com S3 (SeaweedFS no ambiente local; S3 ou R2 em produção).
     *
     * @param pathStyleAccess endereçamento {@code endpoint/bucket/chave}, exigido por SeaweedFS e MinIO
     * @param publicBaseUrl   prefixo das URLs públicas das imagens (padrão: servidas pela própria API)
     */
    public record Storage(
            @NotBlank String endpoint,
            @NotBlank String region,
            @NotBlank String bucket,
            @NotBlank String accessKey,
            @NotBlank String secretKey,
            @DefaultValue("true") boolean pathStyleAccess,
            @NotBlank String publicBaseUrl) {
    }
}
