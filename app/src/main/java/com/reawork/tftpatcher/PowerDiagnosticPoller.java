package com.reawork.tftpatcher;

import java.util.concurrent.CompletableFuture;

/** One outstanding read at a time; all methods and scheduled work use the owner thread. */
final class PowerDiagnosticPoller<T> {
    interface Ticket { void cancel(); }
    interface Scheduler { Ticket post(Runnable action, long delayMs); }
    interface Reader<T> { CompletableFuture<T> read(); }
    interface Listener<T> {
        void onSample(T sample);
        void onError(Throwable error);
        void onRunningChanged(boolean running);
    }

    private final Scheduler scheduler;
    private final Reader<T> reader;
    private final Listener<T> listener;
    private Ticket next;
    private boolean running;
    private boolean inFlight;
    private boolean closed;
    private long epoch;
    private int failures;
    private CompletableFuture<Void> idle = CompletableFuture.completedFuture(null);

    PowerDiagnosticPoller(Scheduler scheduler, Reader<T> reader, Listener<T> listener) {
        this.scheduler = scheduler;
        this.reader = reader;
        this.listener = listener;
    }

    boolean isRunning() { return running; }
    boolean isInFlight() { return inFlight; }
    CompletableFuture<Void> whenIdle() { return idle; }

    void start() {
        if (closed || running) return;
        running = true;
        epoch++;
        failures = 0;
        listener.onRunningChanged(true);
        if (!inFlight) schedule(0);
    }

    void pause() {
        if (closed) return;
        running = false;
        epoch++;
        cancelNext();
        listener.onRunningChanged(false);
    }

    void close() {
        if (closed) return;
        pause();
        closed = true;
        cancelNext();
    }

    private void cancelNext() {
        if (next != null) { next.cancel(); next = null; }
    }

    private void schedule(long delayMs) {
        cancelNext();
        if (running && !closed) next = scheduler.post(this::request, delayMs);
    }

    private void request() {
        next = null;
        if (!running || closed || inFlight) return;
        inFlight = true;
        idle = new CompletableFuture<>();
        final long requestEpoch = epoch;
        CompletableFuture<T> request;
        try {
            request = reader.read();
            if (request == null) throw new IllegalStateException("功率读取未创建请求");
        } catch (Throwable error) {
            request = new CompletableFuture<>();
            request.completeExceptionally(error);
        }
        request.whenComplete((sample, error) -> scheduler.post(() -> complete(requestEpoch, sample, error), 0));
    }

    private void complete(long requestEpoch, T sample, Throwable error) {
        inFlight = false;
        if (closed) { idle.complete(null); return; }
        if (running && requestEpoch == epoch) {
            if (error == null) {
                failures = 0;
                listener.onSample(sample);
            } else {
                failures++;
                listener.onError(error);
            }
        }
        if (running) schedule(requestEpoch != epoch ? 0 : error == null ? 500 : Math.min(3000, failures * 1000L));
        idle.complete(null);
    }
}
