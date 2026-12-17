package dev.xzudev.staffdesk.report;

import java.util.concurrent.*;

/** Runs whole persistence transactions in submission order. */
public final class ReportWriter implements AutoCloseable {
    private final ExecutorService worker = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("StaffDesk-storage-writer").factory());

    public <T> CompletableFuture<T> submit(Callable<T> transaction) {
        var result = new CompletableFuture<T>();
        try {
            worker.execute(() -> {
                try { result.complete(transaction.call()); }
                catch (Exception ex) { result.completeExceptionally(ex); }
            });
        } catch (RejectedExecutionException ex) { result.completeExceptionally(ex); }
        return result;
    }

    @Override public void close() {
        worker.shutdown();
        boolean interrupted = false;
        while (!worker.isTerminated()) {
            try { worker.awaitTermination(1, TimeUnit.DAYS); }
            catch (InterruptedException ex) { interrupted = true; }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }
}
