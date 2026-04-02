package com.example.productivitybuddy.ui;

import com.example.productivitybuddy.model.ProcessInfo;
import com.example.productivitybuddy.registry.ProcessRegistry;
import javafx.application.Platform;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class CategoryViewController {

    @FXML private Label labelCategoryTitle;
    @FXML private Label labelTotalTime;

    @FXML private TableView<ProcessInfo> categoryTable;
    @FXML private TableColumn<ProcessInfo, String> colName;
    @FXML private TableColumn<ProcessInfo, Long>   colPid;
    @FXML private TableColumn<ProcessInfo, Double> colCpu;
    @FXML private TableColumn<ProcessInfo, Long>   colRam;
    @FXML private TableColumn<ProcessInfo, Long>   colTime;

    @FXML private BarChart<String, Number> barChart;

    private String category;
    private final ProcessRegistry registry = ProcessRegistry.getInstance();
    private final ObservableList<ProcessInfo> tableData =
            FXCollections.observableArrayList();
    private ScheduledExecutorService uiRefreshScheduler;

    @FXML
    public void initialize() {
        setupTableColumns();
        categoryTable.setItems(tableData);
    }

    public void setCategory(String category) {
        this.category = category;
        labelCategoryTitle.setText("Kategorija: " + category);
        barChart.setTitle("Top 10 - " + category);
        startUiRefresh();
    }

    private void setupTableColumns() {
        colName.setCellValueFactory(cellData ->
                new SimpleStringProperty(
                        cellData.getValue().getOriginalName()));

        colPid.setCellValueFactory(cellData ->
                new SimpleLongProperty(
                        cellData.getValue().getPid()).asObject());

        colCpu.setCellValueFactory(cellData ->
                new SimpleDoubleProperty(
                        Math.round(cellData.getValue().getCpuUsage() * 100.0) / 100.0
                ).asObject());

        colRam.setCellValueFactory(cellData ->
                new SimpleLongProperty(
                        cellData.getValue().getRamUsageMB()).asObject());

        colTime.setCellValueFactory(cellData ->
                new SimpleLongProperty(
                        cellData.getValue().getAccumulatedTimeSeconds()).asObject());
    }

    private void startUiRefresh() {
        uiRefreshScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r);
            t.setName("CategoryView-UIRefresh");
            t.setDaemon(true);
            return t;
        });

        uiRefreshScheduler.scheduleAtFixedRate(
                new Runnable() {
                    @Override
                    public void run() {
                        List<ProcessInfo> allProcesses = registry.getAllProcesses();
                        List<ProcessInfo> filtered = filterByCategory(allProcesses);
                        List<ProcessInfo> aggregated = aggregateByName(filtered);

                        List<ProcessInfo> sortedAll = sortByTime(aggregated);

                        List<ProcessInfo> top10 = getTop10ByTime(aggregated);
                        long totalTime = calculateTotalTime(aggregated);

                        Platform.runLater(new Runnable() {
                            @Override
                            public void run() {
                                refreshTable(sortedAll);
                                refreshBarChart(top10);
                                labelTotalTime.setText("Ukupno vreme: "
                                        + formatTime(totalTime));
                            }
                        });
                    }
                },
                0, 2, TimeUnit.SECONDS
        );
    }

    private List<ProcessInfo> filterByCategory(List<ProcessInfo> all) {
        List<ProcessInfo> filtered = new ArrayList<>();
        for (ProcessInfo p : all) {
            if (p.getCategory().equals(category)) {
                filtered.add(p);
            }
        }
        return filtered;
    }

    private List<ProcessInfo> aggregateByName(List<ProcessInfo> processes) {
        Map<String, Long> totalTime = new LinkedHashMap<>();
        Map<String, Double> maxCpu = new LinkedHashMap<>();
        Map<String, Long> totalRam = new LinkedHashMap<>();
        Map<String, ProcessInfo> byName = new LinkedHashMap<>();

        for (ProcessInfo p : processes) {
            String name = p.getOriginalName();
            if (!byName.containsKey(name)) {
                byName.put(name, p);
                totalTime.put(name, p.getAccumulatedTimeSeconds());
                maxCpu.put(name, p.getCpuUsage());
                totalRam.put(name, p.getRamUsageMB());
            } else {
                totalTime.put(name, totalTime.get(name) + p.getAccumulatedTimeSeconds());
                maxCpu.put(name, Math.max(maxCpu.get(name), p.getCpuUsage()));
                totalRam.put(name, totalRam.get(name) + p.getRamUsageMB());
            }
        }
        // KOPIJE
        List<ProcessInfo> result = new ArrayList<>();
        for (String name : byName.keySet()) {
            ProcessInfo original = byName.get(name);
            ProcessInfo copy = new ProcessInfo(
                    original.getPid(),
                    original.getOriginalName(),
                    original.getStartTime()
            );
            copy.setAliasName(original.getAliasName());
            copy.setCategory(original.getCategory());
            copy.setCpuUsage(maxCpu.get(name));
            copy.setRamUsageMB(totalRam.get(name));
            copy.setTotalTimeSeconds(totalTime.get(name));
            copy.setTrackingFrozen(original.isTrackingFrozen());
            result.add(copy);
        }

        return result;
    }

    private List<ProcessInfo> sortByTime(List<ProcessInfo> processes) {
        List<ProcessInfo> sorted = new ArrayList<>(processes);
        Collections.sort(sorted, new Comparator<ProcessInfo>() {
            @Override
            public int compare(ProcessInfo first, ProcessInfo second) {
                return Long.compare(
                        second.getAccumulatedTimeSeconds(),
                        first.getAccumulatedTimeSeconds()
                );
            }
        });
        return sorted;
    }

    private List<ProcessInfo> getTop10ByTime(List<ProcessInfo> processes) {
        List<ProcessInfo> sorted = sortByTime(processes);
        int limit = Math.min(10, sorted.size());
        return new ArrayList<>(sorted.subList(0, limit));
    }

    private long calculateTotalTime(List<ProcessInfo> processes) {
        long total = 0;
        for (ProcessInfo p : processes) {
            total += p.getAccumulatedTimeSeconds();
        }
        return total;
    }

    private void refreshTable(List<ProcessInfo> sorted) {
        tableData.clear();
        tableData.addAll(sorted);
    }

    private void refreshBarChart(List<ProcessInfo> top10) {
        barChart.getData().clear();

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        series.setName("Vreme (s)");

        for (ProcessInfo p : top10) {
            String name = p.getAliasName();
            if (name == null) {
                name = p.getOriginalName();
            } else if (name.length() > 12) {
                name = name.substring(0, 12) + "...";
            }
            series.getData().add(new XYChart.Data<>(
                    name,
                    p.getAccumulatedTimeSeconds()
            ));
        }

        barChart.getData().add(series);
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
    private void onBack() {
        stopUiRefresh();
        Stage stage = (Stage) labelCategoryTitle.getScene().getWindow();
        stage.close();
    }

    public void stopUiRefresh() {
        if (uiRefreshScheduler != null) {
            uiRefreshScheduler.shutdown();
        }
    }
}