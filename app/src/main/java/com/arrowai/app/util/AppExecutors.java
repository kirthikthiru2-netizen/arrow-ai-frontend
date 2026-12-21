package com.arrowai.app.util;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Centralized application executors keeping disk, network, and local LLM inference off the main thread.
 */
public final class AppExecutors {

    private static volatile AppExecutors instance;

    private final ExecutorService diskIo;
    private final ExecutorService networkIo;
    private final ExecutorService inferenceExecutor;
    private final Executor mainThread;

    private AppExecutors() {
        this.diskIo = Executors.newFixedThreadPool(2);
        this.networkIo = Executors.newFixedThreadPool(3);
        this.inferenceExecutor = Executors.newSingleThreadExecutor();
        this.mainThread = new MainThreadExecutor();
    }

    public static AppExecutors getInstance() {
        if (instance == null) {
            synchronized (AppExecutors.class) {
                if (instance == null) {
                    instance = new AppExecutors();
                }
            }
        }
        return instance;
    }

    public ExecutorService diskIo() {
        return diskIo;
    }

    public ExecutorService networkIo() {
        return networkIo;
    }

    public ExecutorService inference() {
        return inferenceExecutor;
    }

    public Executor mainThread() {
        return mainThread;
    }

    private static final class MainThreadExecutor implements Executor {
        private final Handler mainHandler = new Handler(Looper.getMainLooper());

        @Override
        public void execute(Runnable command) {
            mainHandler.post(command);
        }
    }
}
