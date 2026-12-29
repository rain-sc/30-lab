package com.thirtylab.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record UpdatePlayerRequest(
        @Schema(description = "true = 停用（同時踢下線）、false = 重新啟用", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean disabled
) {
    public Map<String, Object> auditDetail() {
        return Map.of("disabled", disabled);
    }
}
