package dev.infrai.backlog;

import java.util.List;

public interface BatchGateway {
    void publishPacingSignal(String payload, String idempotencyKey);

    String submitImageBatch(List<String> images, String idempotencyKey);

    String imageBatchStatus(String batchId);
}
