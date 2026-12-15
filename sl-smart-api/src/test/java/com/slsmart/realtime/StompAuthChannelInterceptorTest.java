package com.slsmart.realtime;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.security.TokenClaims;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class StompAuthChannelInterceptorTest {

    @Mock
    private JwtDecoder decoder;

    @Test
    void connectRequiresBearerAndSubscribeChecksStoreAndPermission() {
        StompAuthChannelInterceptor interceptor = new StompAuthChannelInterceptor(decoder);
        UUID storeId = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(UUID.randomUUID().toString())
                .claim(TokenClaims.PRINCIPAL_TYPE, PrincipalType.USER.name())
                .claim(TokenClaims.TENANT_ID, UUID.randomUUID().toString())
                .claim(TokenClaims.ROLES, List.of("WAITER"))
                .claim(TokenClaims.PERMISSIONS, List.of("TAB_MANAGE"))
                .claim(TokenClaims.STORE_IDS, List.of(storeId.toString()))
                .build();
        when(decoder.decode("abc")).thenReturn(jwt);

        StompHeaderAccessor connect = StompHeaderAccessor.create(StompCommand.CONNECT);
        connect.setLeaveMutable(true);
        Message<byte[]> without = MessageBuilder.createMessage(new byte[0], connect.getMessageHeaders());
        assertThatThrownBy(() -> interceptor.preSend(without, null))
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);

        connect.setNativeHeader("Authorization", "Bearer abc");
        Message<byte[]> withToken = MessageBuilder.createMessage(new byte[0], connect.getMessageHeaders());
        interceptor.preSend(withToken, null);

        StompHeaderAccessor sub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        sub.setLeaveMutable(true);
        sub.setUser(new JwtAuthenticationToken(jwt, List.of()));
        sub.setDestination("/topic/store." + storeId + ".floor");
        interceptor.preSend(MessageBuilder.createMessage(new byte[0], sub.getMessageHeaders()), null);

        sub.setDestination("/topic/store." + storeId + ".kitchen");
        assertThatThrownBy(() -> interceptor.preSend(
                MessageBuilder.createMessage(new byte[0], sub.getMessageHeaders()), null))
                .isInstanceOf(AccessDeniedException.class);

        StompHeaderAccessor send = StompHeaderAccessor.create(StompCommand.SEND);
        send.setLeaveMutable(true);
        assertThatThrownBy(() -> interceptor.preSend(
                MessageBuilder.createMessage(new byte[0], send.getMessageHeaders()), null))
                .isInstanceOf(AccessDeniedException.class);
    }
}
