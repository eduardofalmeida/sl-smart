package com.slsmart.identity.dto;

import com.slsmart.identity.domain.UserStatus;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record UserFilter(@Size(max = 120) String search, UserStatus status, @Size(max = 30) String role,
                         UUID storeId) {
}
