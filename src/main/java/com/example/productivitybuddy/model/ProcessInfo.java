package com.example.productivitybuddy.model;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Predstavlja jedan praćeni proces u aplikaciji.
 * Koristi atomic tipove jer više niti čita/menja ove vrednosti.
 */
public class ProcessInfo {


    private final long pid;
    private final String originalName;
    private final long startTime;

    private volatile String aliasName;
    private volatile String category;
    private final AtomicBoolean trackingFrozen = new AtomicBoolean(false);

    private volatile double cpuUsage;
    private volatile long ramUsageMB;


    private final AtomicLong totalTimeSeconds = new AtomicLong(0);
    private final AtomicLong sessionStartTime = new AtomicLong(
            System.currentTimeMillis()
    );

    public ProcessInfo(long pid, String originalName, long startTime) {
        this.pid = pid;
        this.originalName = originalName;
        this.startTime = startTime;
        this.aliasName = originalName;
        this.category = "Uncategorized";
        this.sessionStartTime.set(System.currentTimeMillis());
    }
    //ukupno
    public long getAccumulatedTimeSeconds() {
        if (trackingFrozen.get()) {
            return totalTimeSeconds.get();
        }
        long sessionSeconds =
                (System.currentTimeMillis() - sessionStartTime.get()) / 1000;
        return totalTimeSeconds.get() + sessionSeconds;
    }
   //pri save i shutdown
    public void flushSessionTime() {
        if (!trackingFrozen.get()) {
            long now = System.currentTimeMillis();
            long sessionSeconds = (now - sessionStartTime.get()) / 1000;
            totalTimeSeconds.addAndGet(sessionSeconds);
            sessionStartTime.set(now);
        }
    }

    public void setTrackingFrozen(boolean frozen) {
        if (frozen && !trackingFrozen.get()) {
            flushSessionTime();
        } else if (!frozen && trackingFrozen.get()) {
            sessionStartTime.set(System.currentTimeMillis());
        }
        trackingFrozen.set(frozen);
    }


    public long getPid() {
        return pid;
    }

    public String getOriginalName() {
        return originalName;
    }

    public String getAliasName() {
        return aliasName;
    }

    public void setAliasName(String aliasName) {
        this.aliasName = aliasName;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public boolean isTrackingFrozen() {
        return trackingFrozen.get();
    }

    public double getCpuUsage() {
        return cpuUsage;
    }

    public void setCpuUsage(double cpuUsage) {
        this.cpuUsage = cpuUsage;
    }

    public long getRamUsageMB() {
        return ramUsageMB;
    }

    public void setRamUsageMB(long ramUsageMB) {
        this.ramUsageMB = ramUsageMB;
    }

    public long getTotalTimeSeconds() {
        return totalTimeSeconds.get();
    }

    public void setTotalTimeSeconds(long value) {
        this.totalTimeSeconds.set(value);
    }

    @Override
    public String toString() {
        return "ProcessInfo{pid=" + pid
                + ", name='" + originalName
                + "', category='" + category + "'}";
    }
}