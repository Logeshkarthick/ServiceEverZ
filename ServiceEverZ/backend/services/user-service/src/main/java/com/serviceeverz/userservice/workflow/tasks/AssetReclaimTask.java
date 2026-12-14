package com.serviceeverz.userservice.workflow.tasks;

import java.util.Map;

import org.kie.api.runtime.process.ProcessContext;
import org.springframework.stereotype.Component;

import com.serviceeverz.userservice.client.AssetServiceClient;
import com.serviceeverz.userservice.common.dto.ApiResponse;

/**
 * jBPM script-task handler for the "Asset Reclaim" step of the
 * user-offboarding-process BPMN2 process. This is the cross-service call
 * into asset-service that reclaims any assets (hardware, licenses, access
 * cards, etc.) still assigned to the user being offboarded.
 *
 * Failures are recorded rather than thrown so the offboarding process
 * still completes and reports the outcome of every step.
 */
@Component
public class AssetReclaimTask {

    private final AssetServiceClient assetServiceClient;

    public AssetReclaimTask(AssetServiceClient assetServiceClient) {
        this.assetServiceClient = assetServiceClient;
    }

    @SuppressWarnings("unchecked")
    public void execute(ProcessContext kcontext) {
        Long userId = (Long) kcontext.getVariable("userId");
        Map<String, Object> results = (Map<String, Object>) kcontext.getVariable("resultHolder");

        String status;
        String message = null;
        try {
            ApiResponse<String> response = assetServiceClient.reclaimAssetsForUser(userId);
            status = (response != null && response.isSuccess()) ? "SUCCESS" : "FAILED";
            message = response != null ? response.getMessage() : null;
        } catch (Exception e) {
            status = "FAILED";
            message = e.getMessage();
        }

        kcontext.setVariable("assetReclaimStatus", status);

        if (results != null) {
            results.put("assetReclaim", status);
            if (message != null) {
                results.put("assetReclaimMessage", message);
            }
        }
    }
}
