package com.slsmart.shared.domain;

import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import java.util.List;
import java.util.Objects;

/** Controle de concorrência otimista para edições vindas do cliente. */
public final class Versions {

    private Versions() {
    }

    /** Exige que o cliente tenha editado a versão atual do registro. */
    public static void ensure(BaseEntity entity, Long expectedVersion) {
        if (expectedVersion == null) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Um ou mais campos estão inválidos.",
                    List.of(new ErrorDetail("version", "Informe a versão do registro.", "NotNull")));
        }
        if (!Objects.equals(entity.getVersion(), expectedVersion)) {
            throw new ApiException(ErrorCode.CONCURRENT_MODIFICATION,
                    "O registro foi alterado por outra operação. Atualize os dados e tente novamente.");
        }
    }
}
