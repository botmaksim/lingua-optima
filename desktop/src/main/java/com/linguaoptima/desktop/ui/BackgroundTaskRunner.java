/**
 * @file BackgroundTaskRunner.java
 * @brief Async task execution abstraction decoupling SwingWorker threads from testable panel logic.
 */
package com.linguaoptima.desktop.ui;

import javax.swing.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * @brief Executes blocking network calls cleanly off the Event Dispatch Thread (EDT) or synchronously in unit tests.
 */
public interface BackgroundTaskRunner {

    /**
     * @brief Runs a typed background job and routes completion/errors to UI callbacks.
     * @param work Blocking task supplying a typed result.
     * @param onSuccess Success callback invoked with result.
     * @param onError Failure callback invoked with thrown exception.
     */
    <T> void runAsync(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError);

    /**
     * @brief Production SwingWorker-backed runner marshalling results back onto the AWT EDT.
     */
    BackgroundTaskRunner SWING_WORKER = new BackgroundTaskRunner() {
        @Override
        public <T> void runAsync(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
            SwingWorker<T, Void> worker = new SwingWorker<>() {
                @Override
                protected T doInBackground() throws Exception {
                    return work.call();
                }

                @Override
                protected void done() {
                    try {
                        T result = get();
                        if (onSuccess != null) {
                            onSuccess.accept(result);
                        }
                    } catch (Exception ex) {
                        Throwable root = ex.getCause() != null ? ex.getCause() : ex;
                        if (onError != null) {
                            onError.accept(root);
                        }
                    }
                }
            };
            worker.execute();
        }
    };

    /**
     * @brief Deterministic synchronous runner for headless JUnit 5 tests without background thread races.
     */
    BackgroundTaskRunner SYNCHRONOUS = new BackgroundTaskRunner() {
        @Override
        public <T> void runAsync(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
            try {
                T result = work.call();
                if (onSuccess != null) {
                    onSuccess.accept(result);
                }
            } catch (Throwable ex) {
                if (onError != null) {
                    onError.accept(ex);
                }
            }
        }
    };
}
