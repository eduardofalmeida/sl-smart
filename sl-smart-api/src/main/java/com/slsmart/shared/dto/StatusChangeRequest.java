package com.slsmart.shared.dto;

import jakarta.validation.constraints.Size;

/** Motivo opcional de ativação/desativação, registrado na auditoria. */
public record StatusChangeRequest(@Size(max = 500) String reason) {
}
