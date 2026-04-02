package com.example.productivitybuddy.watcher;

import com.example.productivitybuddy.config.AppConfig;
import com.example.productivitybuddy.executor.FileExecutorService;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;


public class WatcherService {

    private static final WatcherService INSTANCE = new WatcherService();

    private final AppConfig config = AppConfig.getInstance();
    private final FileExecutorService fileExecutorService =
            FileExecutorService.getInstance();

    private final BlockingQueue<Path> changedFiles =
            new LinkedBlockingQueue<>(10);

    private WatcherProducer producer;
    private WatcherConsumer consumer;
    private Thread producerThread;
    private Thread consumerThread;

    private WatcherService() {
    }

    public static WatcherService getInstance() {
        return INSTANCE;
    }

    public void start() {
        Path filePath = Paths.get(config.getMappingFile()).toAbsolutePath();

        producer = new WatcherProducer(changedFiles, filePath.getParent(), filePath.getFileName().toString());
        consumer = new WatcherConsumer(changedFiles, fileExecutorService, config.getMappingFile());

        producerThread = new Thread(producer);
        producerThread.setName("WatcherService-Producer");
        producerThread.setDaemon(true);
        producerThread.start();

        consumerThread = new Thread(consumer);
        consumerThread.setName("WatcherService-Consumer");
        consumerThread.setDaemon(true);
        consumerThread.start();

        System.out.println("WatcherService pokrenut. Prati: "
                + config.getMappingFile());
    }

    public void stop() {
        producer.stop();
        consumer.stop();
        producerThread.interrupt();
        consumerThread.interrupt();
        System.out.println("WatcherService zaustavlja se...");
    }
}