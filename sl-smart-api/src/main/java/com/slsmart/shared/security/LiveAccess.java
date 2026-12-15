package com.slsmart.shared.security;

import com.slsmart.shared.exception.ErrorCode;
import java.util.Optional;
import java.util.UUID;

/**
 * Revalida, no banco, se o usuário do access token ainda pode operar.
 * O token pode estar válido por até 15 minutos depois de uma desativação ou perda de loja.
 */
public interface LiveAccess {

    /**
     * @param storeId loja do header, ou nulo quando a requisição não informa loja
     * @param requestUri caminho usado para liberar a troca de senha
     */
    Optional<ErrorCode> denial(AuthenticatedPrincipal principal, UUID storeId, String requestUri);
}
