package com.example.productivitybuddy.ui;

import com.example.productivitybuddy.main.DaemonThreadFactory;
import com.example.productivitybuddy.model.ProcessInfo;
import com.example.productivitybuddy.registry.ProcessRegistry;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class ProcessDetailController {

    @FXML private Label labelProcessName;
    @FXML private Label labelPid;
    @FXML private Label labelCpu;
    @FXML private Label labelRam;
    @FXML private Label labelRankCpu;
    @FXML private Label labelRankRam;
    @FXML private Label labelTime;
    @FXML private Label labelCategory;
    @FXML private Label labelFreezeStatus;
    @FXML private TextField fieldAlias;
    @FXML private ComboBox<String> comboCategory;
    @FXML private Button btnFreeze;

    private ProcessInfo processInfo;
    private final ProcessRegistry registry = ProcessRegistry.getInstance();
    private ScheduledExecutorService uiRefreshScheduler;

    @FXML
    public void initialize() {
        comboCategory.setItems(FXCollections.observableArrayList(
                "Work", "Fun", "Other", "Uncategorized"
        ));
    }

    public void setProcess(ProcessInfo processInfo) {
        this.processInfo = processInfo;
        labelProcessName.setText(processInfo.getAliasName());
        labelPid.setText("PID: " + processInfo.getPid());
        fieldAlias.setText(processInfo.getAliasName());
        comboCategory.setValue(processInfo.getCategory());
        startUiRefresh();
    }

    private void startUiRefresh() {
        uiRefreshScheduler = Executors.newSingleThreadScheduledExecutor(
                new DaemonThreadFactory("ProcessDetail-UIRefresh")
        );

        uiRefreshScheduler.scheduleAtFixedRate(
                new Runnable() {
                    @Override
                    public void run() {
                        List<ProcessInfo> allProcesses = registry.getAllProcesses();
                        int rankCpu = calculateRankByCpu(allProcesses);
                        int rankRam = calculateRankByRam(allProcesses);
                        int total = allProcesses.size();

                        Platform.runLater(new Runnable() {
                            @Override
                            public void run() {
                                refreshMetrics(rankCpu, rankRam, total);
                            }
                        });
                    }
                },
                0, 1, TimeUnit.SECONDS
        );
    }

    private void refreshMetrics(int rankCpu, int rankRam, int total) {
        // Proveravamo da li proces još postoji
        ProcessInfo fresh = registry.getProcess(
                processInfo.getOriginalName(), processInfo.getPid());

        if (fresh == null) {
            // Proces se ugasio — zaustavljamo refresh i zatvaramo prozor
            stopUiRefresh();
            labelFreezeStatus.setText("Proces ugašen");
            labelFreezeStatus.setStyle("-fx-text-fill: red;");
            return;
        }

        labelCpu.setText(String.format("%.2f%%", fresh.getCpuUsage()));
        labelRam.setText(fresh.getRamUsageMB() + " MB");
        labelRankCpu.setText(rankCpu + " / " + total);
        labelRankRam.setText(rankRam + " / " + total);
        labelTime.setText(formatTime(fresh.getAccumulatedTimeSeconds()));
        labelCategory.setText(fresh.getCategory());
        labelProcessName.setText(fresh.getAliasName());

        if (fresh.isTrackingFrozen()) {
            labelFreezeStatus.setText("❄ Zamrznuto");
            labelFreezeStatus.setStyle("-fx-text-fill: #3498db;");
            btnFreeze.setText("Unfreeze Tracking");
        } else {
            labelFreezeStatus.setText("● Aktivno");
            labelFreezeStatus.setStyle("-fx-text-fill: green;");
            btnFreeze.setText("Freeze Tracking");
        }
    }

    private int calculateRankByCpu(List<ProcessInfo> allProcesses) {
        int rank = 1;
        double myCpu = processInfo.getCpuUsage();
        for (ProcessInfo other : allProcesses) {
            if (other.getPid() != processInfo.getPid()
                    && other.getCpuUsage() > myCpu) {
                rank++;
            }
        }
        return rank;
    }

    private int calculateRankByRam(List<ProcessInfo> allProcesses) {
        int rank = 1;
        long myRam = processInfo.getRamUsageMB();
        for (ProcessInfo other : allProcesses) {
            if (other.getPid() != processInfo.getPid()
                    && other.getRamUsageMB() > myRam) {
                rank++;
            }
        }
        return rank;
    }

    private String formatTime(long totalSeconds) {
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        if (hours > 0) {
            return hours + "h " + minutes + "m " + seconds + "s";
        } else if (minutes > 0) {
            return minutes + "m " + seconds + "s";
        } else {
            return seconds + "s";
        }
    }

    @FXML
    private void onSetAlias() {
        String alias = fieldAlias.getText().trim();
        if (!alias.isEmpty()) {
            // Postavlja alias za SVE instance sa istim imenom
            registry.setAliasForName(processInfo.getOriginalName(), alias);
            labelProcessName.setText(alias);
        }
    }

    @FXML
    private void onSetCategory() {
        String category = comboCategory.getValue();
        if (category != null) {
            // Postavlja kategoriju za SVE instance sa istim imenom
            registry.setCategoryForName(processInfo.getOriginalName(), category);
            labelCategory.setText(category);
        }
    }

    @FXML
    private void onFreezeTracking() {
        boolean currentlyFrozen = processInfo.isTrackingFrozen();
        processInfo.setTrackingFrozen(!currentlyFrozen);
    }

    @FXML
    private void onKillProcess() {
        long pid = processInfo.getPid();

        ProcessHandle.of(pid).ifPresent(handle -> {
            boolean killed = handle.destroy();
            if (killed) {
                registry.removeProcess(
                        processInfo.getOriginalName(),
                        processInfo.getPid()
                );
                // Gasimo refresh PRVO, pa zatvaramo prozor iz UI niti
                stopUiRefresh();
                Platform.runLater(new Runnable() {
                    @Override
                    public void run() {
                        onBack();
                    }
                });
            } else {
                System.err.println("Nije moguće ugasiti: "
                        + processInfo.getOriginalName());
            }
        });
    }

    @FXML
    private void onBack() {
        stopUiRefresh();
        Stage stage = (Stage) labelProcessName.getScene().getWindow();
        stage.close();
    }

    public void stopUiRefresh() {
        if (uiRefreshScheduler != null) {
            uiRefreshScheduler.shutdown();
        }
    }
}