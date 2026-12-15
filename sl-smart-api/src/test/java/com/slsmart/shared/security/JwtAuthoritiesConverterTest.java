package com.slsmart.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class JwtAuthoritiesConverterTest {

    private final JwtAuthoritiesConverter converter = new JwtAuthoritiesConverter();

    @Test
    void mapsRolesWithPrefixAndPermissionsAsIs() {
        Jwt jwt = baseJwt()
                .claim(TokenClaims.ROLES, List.of("OWNER", "MANAGER"))
                .claim(TokenClaims.PERMISSIONS, List.of("PDV_ACCESS", "REPORTS_VIEW"))
                .build();

        List<String> authorities = converter.convert(jwt).stream().map(GrantedAuthority::getAuthority).toList();

        assertThat(authorities).containsExactlyInAnyOrder("ROLE_OWNER", "ROLE_MANAGER", "PDV_ACCESS", "REPORTS_VIEW");
    }

    @Test
    void tokenWithoutRolesOrPermissionsHasNoAuthorities() {
        assertThat(converter.convert(baseJwt().claim("outra", "x").build())).isEmpty();
    }

    @Test
    void ignoresBlankValues() {
        Jwt jwt = baseJwt().claim(TokenClaims.PERMISSIONS, List.of("", " ", "TAB_MANAGE")).build();

        assertThat(converter.convert(jwt)).extracting(GrantedAuthority::getAuthority).containsExactly("TAB_MANAGE");
    }

    private static Jwt.Builder baseJwt() {
        return Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject("user")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60));
    }
}
