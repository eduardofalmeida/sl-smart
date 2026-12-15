package com.slsmart.experience.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PushSubscribeRequest(
        @NotBlank @Size(max = 500) String endpoint,
        @NotBlank @Size(max = 255) String p256dh,
        @NotBlank @Size(max = 255) String auth,
        @Size(max = 255) String userAgent) {
}
