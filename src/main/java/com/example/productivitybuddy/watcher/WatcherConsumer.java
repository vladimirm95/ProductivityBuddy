package com.example.productivitybuddy.watcher;

import com.example.productivitybuddy.executor.FileExecutorService;

import java.nio.file.Path;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;


public class WatcherConsumer implements Runnable {

    private final BlockingQueue<Path> queue;
    private final FileExecutorService fileExecutorService;
    private final String mappingFile;
    private volatile boolean running = true;

    public WatcherConsumer(BlockingQueue<Path> queue,
                           FileExecutorService fileExecutorService,
                           String mappingFile) {
        this.queue = queue;
        this.fileExecutorService = fileExecutorService;
        this.mappingFile = mappingFile;
    }

    @Override
    public void run() {
        while (running) {
            try {
                // poll(1s) da mogu da proverim running
                Path changed = queue.poll(1, TimeUnit.SECONDS);

                if (changed == null) continue;

                //dok zavrsi pisanje fajla
                Thread.sleep(200);

                if (fileExecutorService.isSelfWriting()) {
                    System.out.println("WatcherConsumer: ignorišemo sopstveni upis.");
                    continue;
                }

                System.out.println("WatcherConsumer: učitavamo izmene iz " + mappingFile);
                fileExecutorService.loadFromFileAsync(mappingFile);

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        System.out.println("WatcherConsumer zaustavljen.");
    }

    public void stop() {
        running = false;
    }
}