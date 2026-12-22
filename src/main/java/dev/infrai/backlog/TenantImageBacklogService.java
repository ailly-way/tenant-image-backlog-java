package dev.infrai.backlog;

import java.util.List;
import java.util.Objects;

public final class TenantImageBacklogService {
    private final BatchGateway gateway;

    public TenantImageBacklogService(BatchGateway gateway) {
        this.gateway = Objects.requireNonNull(gateway);
    }

    public Submission submit(TenantAccount account, String requestId, List<String> images) {
        account.requireBatchAccess();
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("requestId is required");
        }
        if (images == null || images.isEmpty() || images.stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("at least one image reference is required");
        }

        String operationKey = account.tenantId() + ":" + requestId;
        gateway.publishPacingSignal(
                "tenant=" + account.tenantId() + ";request=" + requestId + ";images=" + images.size(),
                operationKey + ":pace");
        String batchId = gateway.submitImageBatch(List.copyOf(images), operationKey + ":batch");
        return new Submission(account.tenantId(), requestId, batchId, "SUBMITTED");
    }

    public record Submission(String tenantId, String requestId, String batchId, String state) {}
}
