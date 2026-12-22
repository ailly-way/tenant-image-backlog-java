package dev.infrai.backlog;

import java.util.Arrays;
import java.util.List;

public final class BacklogWorker {
    private BacklogWorker() {}

    public static void main(String[] args) {
        if (args.length < 3) {
            System.err.println("usage: BacklogWorker <tenant-id> <request-id> <image> [image ...]");
            System.exit(2);
        }

        TenantAccount account = new TenantAccount(args[0]);
        account.activate();
        List<String> images = Arrays.asList(args).subList(2, args.length);
        ServiceConfig config = ServiceConfig.fromEnvironment(System.getenv());
        TenantImageBacklogService service = new TenantImageBacklogService(new InfraiClient(config));

        try {
            TenantImageBacklogService.Submission result = service.submit(account, args[1], images);
            System.out.printf("tenant=%s request=%s batch=%s state=%s%n",
                    result.tenantId(), result.requestId(), result.batchId(), result.state());
        } catch (InfraiClient.InfraiException error) {
            System.err.printf("Infrai request rejected: code=%s status=%d message=%s%n",
                    error.code(), error.statusCode(), error.getMessage());
            System.exit(error.statusCode() >= 400 && error.statusCode() < 500 ? 4 : 5);
        }
    }
}
