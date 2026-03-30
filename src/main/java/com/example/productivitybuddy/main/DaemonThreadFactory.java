package com.example.productivitybuddy.main;

import java.util.concurrent.ThreadFactory;

/**
 * ThreadFactory koji kreira daemon niti.
 * Daemon niti se automatski gase kada se ugasi glavna aplikacija.
 * Koristimo ovo za sve ScheduledExecutorService instance.
 */
public class DaemonThreadFactory implements ThreadFactory {

    private final String threadName;

    public DaemonThreadFactory(String threadName) {
        this.threadName = threadName;
    }

    @Override
    public Thread newThread(Runnable runnable) {
        Thread thread = new Thread(runnable);
        thread.setDaemon(true);
        thread.setName(threadName);
        return thread;
    }
}