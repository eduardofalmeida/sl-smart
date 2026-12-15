package com.slsmart.realtime;

import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.JwtAuthoritiesConverter;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.lang.NonNull;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final Pattern TOPIC = Pattern.compile("^/topic/store\\.([0-9a-fA-F-]{36})\\.(kitchen|floor|delivery)$");
    private final JwtDecoder jwtDecoder;
    private final JwtAuthoritiesConverter authorities = new JwtAuthoritiesConverter();

    public StompAuthChannelInterceptor(JwtDecoder jwtDecoder) {
        this.jwtDecoder = jwtDecoder;
    }

    @Override
    public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        if (accessor.getCommand() == StompCommand.CONNECT) {
            accessor.setUser(authenticate(accessor));
            return message;
        }
        if (accessor.getCommand() == StompCommand.SUBSCRIBE) {
            authorizeSubscribe(accessor);
        }
        if (accessor.getCommand() == StompCommand.SEND) {
            throw new AccessDeniedException("Clientes não enviam mensagens neste canal.");
        }
        return message;
    }

    private JwtAuthenticationToken authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new AuthenticationCredentialsNotFoundException("Informe o access token no CONNECT.");
        }
        Jwt jwt = jwtDecoder.decode(header.substring("Bearer ".length()).trim());
        AuthenticatedPrincipal principal = AuthenticatedPrincipal.from(jwt);
        if (principal.passwordChangeRequired()) {
            throw new AccessDeniedException("Defina uma nova senha antes de continuar.");
        }
        return new JwtAuthenticationToken(jwt, authorities.convert(jwt));
    }

    private void authorizeSubscribe(StompHeaderAccessor accessor) {
        if (!(accessor.getUser() instanceof JwtAuthenticationToken token) || !token.isAuthenticated()) {
            throw new AuthenticationCredentialsNotFoundException("Sessão WebSocket não autenticada.");
        }
        AuthenticatedPrincipal principal = AuthenticatedPrincipal.from(token.getToken());
        Matcher matcher = TOPIC.matcher(accessor.getDestination() == null ? "" : accessor.getDestination());
        if (!matcher.matches()) {
            throw new AccessDeniedException("Tópico WebSocket não permitido.");
        }
        UUID storeId = UUID.fromString(matcher.group(1));
        if (!principal.storeIds().contains(storeId)) {
            throw new AccessDeniedException("Sem acesso à loja deste tópico.");
        }
        String channel = matcher.group(2);
        if ("kitchen".equals(channel) && !principal.hasPermission("KITCHEN_VIEW")) {
            throw new AccessDeniedException("Sem permissão para o painel da cozinha.");
        }
        if ("floor".equals(channel) && !principal.hasPermission("TAB_MANAGE")) {
            throw new AccessDeniedException("Sem permissão para o mapa de mesas.");
        }
        if ("delivery".equals(channel) && !principal.hasPermission("DELIVERY_MANAGE")) {
            throw new AccessDeniedException("Sem permissão para o painel de delivery.");
        }
    }
}
