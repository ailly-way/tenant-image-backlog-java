package dev.infrai.backlog;

import java.util.ArrayList;
import java.util.List;

public final class TenantImageBacklogServiceTest {
    public static void main(String[] args) {
        activeTenantPublishesBeforeSubmitting();
        suspendedTenantCannotSubmit();
        System.out.println("TenantImageBacklogServiceTest: PASS");
    }

    private static void activeTenantPublishesBeforeSubmitting() {
        RecordingGateway gateway = new RecordingGateway();
        TenantAccount account = new TenantAccount("tenant-ledger");
        account.activate();

        TenantImageBacklogService.Submission result = new TenantImageBacklogService(gateway)
                .submit(account, "onboarding-042", List.of("https://assets.example/front.png", "https://assets.example/back.png"));

        check(result.state().equals("SUBMITTED"), "submission state");
        check(result.batchId().equals("batch-314"), "batch id");
        check(gateway.calls.equals(List.of("publish:tenant=tenant-ledger;request=onboarding-042;images=2",
                "submit:2")), "queue pacing must happen before batch submission");
        check(gateway.keys.equals(List.of("tenant-ledger:onboarding-042:pace",
                "tenant-ledger:onboarding-042:batch")), "write calls need stable, distinct keys");
    }

    private static void suspendedTenantCannotSubmit() {
        RecordingGateway gateway = new RecordingGateway();
        TenantAccount account = new TenantAccount("tenant-review");
        account.activate();
        account.suspend();

        try {
            new TenantImageBacklogService(gateway).submit(account, "review-007", List.of("image-a"));
            throw new AssertionError("suspended account was accepted");
        } catch (IllegalStateException expected) {
            check(gateway.calls.isEmpty(), "rejected account must not publish or submit");
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class RecordingGateway implements BatchGateway {
        private final List<String> calls = new ArrayList<>();
        private final List<String> keys = new ArrayList<>();

        @Override
        public void publishPacingSignal(String payload, String idempotencyKey) {
            calls.add("publish:" + payload);
            keys.add(idempotencyKey);
        }

        @Override
        public String submitImageBatch(List<String> images, String idempotencyKey) {
            calls.add("submit:" + images.size());
            keys.add(idempotencyKey);
            return "batch-314";
        }

        @Override
        public String imageBatchStatus(String batchId) {
            return "{\"ok\":true}";
        }
    }
}
