package dev.infrai.backlog;

import java.util.Objects;

public final class TenantAccount {
    public enum State { ONBOARDING, ACTIVE, SUSPENDED, CLOSED }

    private final String tenantId;
    private State state;

    public TenantAccount(String tenantId) {
        this.tenantId = Objects.requireNonNull(tenantId);
        this.state = State.ONBOARDING;
    }

    public String tenantId() {
        return tenantId;
    }

    public State state() {
        return state;
    }

    public void activate() {
        requireState(State.ONBOARDING);
        state = State.ACTIVE;
    }

    public void suspend() {
        requireState(State.ACTIVE);
        state = State.SUSPENDED;
    }

    public void reinstate() {
        requireState(State.SUSPENDED);
        state = State.ACTIVE;
    }

    public void close() {
        if (state == State.CLOSED) {
            throw new IllegalStateException("account is already closed");
        }
        state = State.CLOSED;
    }

    public void requireBatchAccess() {
        if (state != State.ACTIVE) {
            throw new IllegalStateException("image batches require an active tenant account");
        }
    }

    private void requireState(State expected) {
        if (state != expected) {
            throw new IllegalStateException("expected " + expected + " account, found " + state);
        }
    }
}
