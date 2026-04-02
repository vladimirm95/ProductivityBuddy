package com.example.productivitybuddy.scanner;

import com.example.productivitybuddy.executor.ProcessInfoDto;
import com.example.productivitybuddy.model.ProcessInfo;
import com.example.productivitybuddy.registry.ProcessRegistry;
import oshi.software.os.OSProcess;
import oshi.software.os.OperatingSystem;

import java.util.List;
import java.util.concurrent.RecursiveAction;

public class ProcessScanTask extends RecursiveAction {

    private static final int BORDER  = 10;

    private final List<OSProcess> processList;
    private final int fromIndex;
    private final int toIndex;
    private final ProcessRegistry registry;
    private final OperatingSystem os;

    public ProcessScanTask(List<OSProcess> processList, int fromIndex,
                           int toIndex, OperatingSystem operatingSystem) {
        this.processList = processList;
        this.fromIndex = fromIndex;
        this.toIndex = toIndex;
        this.registry = ProcessRegistry.getInstance();
        this.os = operatingSystem;
    }

    @Override
    protected void compute() {
        int count = toIndex - fromIndex;

        if (count <= BORDER) {
            processSegment();
        } else {
            int mid = fromIndex + count / 2;

            ProcessScanTask leftTask = new ProcessScanTask(
                    processList, fromIndex, mid, os);
            ProcessScanTask rightTask = new ProcessScanTask(
                    processList, mid, toIndex, os);

            leftTask.fork();
            rightTask.compute();
            leftTask.join();
        }
    }

    private void processSegment() {
        for (int i = fromIndex; i < toIndex; i++) {
            OSProcess osProcess = processList.get(i);
            try {
                processOneProcess(osProcess);
            } catch (Exception e) {
                System.out.println("Proces se ugasio tokom skeniranja: "
                        + e.getMessage());
            }
        }
    }

    private void processOneProcess(OSProcess osProcess) {
        if (osProcess == null) {
            return;
        }

        long pid = osProcess.getProcessID();
        String processName = osProcess.getName();

        if (processName == null || processName.isEmpty()) {
            processName = "Unknown_" + pid;
        }

        long startTime = osProcess.getStartTime();

        // CPU
        double cpuUsage = 0.0;
        try {
            OSProcess freshProcess = os.getProcess((int) pid);
            if (freshProcess != null) {
                cpuUsage = freshProcess
                        .getProcessCpuLoadBetweenTicks(osProcess) * 100.0;
            }
        } catch (Exception e) {
            cpuUsage = 0.0;
        }
        // RAM
        long ramUsageMB = 0;
        try {
            ramUsageMB = osProcess.getResidentSetSize() / (1024 * 1024);
        } catch (Exception e) {
            ramUsageMB = 0;
        }

        ProcessInfo existing = registry.getProcess(processName, pid);

        if (existing != null) {
            if (existing.getStartTime() != startTime) {
                registry.removeProcess(processName, pid);
                existing = null;
            } else {
                // azuriram
                existing.setCpuUsage(cpuUsage);
                existing.setRamUsageMB(ramUsageMB);
            }

        } else {

            ProcessInfo newProcess = new ProcessInfo(pid, processName, startTime);
            newProcess.setCpuUsage(cpuUsage);
            newProcess.setRamUsageMB(ramUsageMB);


            ProcessInfoDto pending = registry.getPendingMapping(processName);
            if (pending != null) {
                newProcess.setAliasName(pending.aliasName);
                newProcess.setCategory(pending.category);
                newProcess.setTotalTimeSeconds(pending.totalTimeSeconds);
                newProcess.setTrackingFrozen(pending.isTrackingFreezed);
                registry.removePendingMapping(processName);
            }

            ProcessInfo winner = registry.putIfAbsent(newProcess);
            if (winner != null) {
                // Druga nit je bila brza onda samo azuriranje
                winner.setCpuUsage(cpuUsage);
                winner.setRamUsageMB(ramUsageMB);
            }
        }
    }
}