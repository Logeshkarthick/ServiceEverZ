package com.serviceeverz.userservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import com.serviceeverz.userservice.common.dto.ApiResponse;

// ── NEW (jBPM offboarding workflow): Feign client used only by the
//    User Offboarding process's "Asset Reclaim" task to hand back any
//    assets (laptops, licenses, access cards, etc.) held by a user who
//    is being deactivated. Registered with Eureka the same way
//    role-service / email-service already are. ─────────────────────────────
@FeignClient(name = "asset-service")
public interface AssetServiceClient {

    @PostMapping("/api/v1/internal/assets/reclaim/{userId}")
    ApiResponse<String> reclaimAssetsForUser(@PathVariable("userId") Long userId);
}
