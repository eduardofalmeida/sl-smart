package com.slsmart.shared.security;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.core.convert.converter.Converter;
import org.springframework.lang.NonNull;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Converte as claims {@code roles} e {@code permissions} em authorities do Spring Security.
 * Papéis recebem o prefixo {@code ROLE_}; permissões granulares são usadas como estão
 * (ex.: {@code PDV_ACCESS}), permitindo {@code hasAuthority('PDV_ACCESS')}.
 */
public class JwtAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    @Override
    public Collection<GrantedAuthority> convert(@NonNull Jwt jwt) {
        Stream<GrantedAuthority> roles = claimValues(jwt, TokenClaims.ROLES).stream()
                .map(role -> new SimpleGrantedAuthority(TokenClaims.ROLE_AUTHORITY_PREFIX + role));
        Stream<GrantedAuthority> permissions = claimValues(jwt, TokenClaims.PERMISSIONS).stream()
                .map(SimpleGrantedAuthority::new);
        return Stream.concat(roles, permissions).toList();
    }

    private static List<String> claimValues(Jwt jwt, String claim) {
        List<String> values = jwt.getClaimAsStringList(claim);
        return values == null ? List.of() : values.stream().filter(v -> v != null && !v.isBlank()).toList();
    }
}
