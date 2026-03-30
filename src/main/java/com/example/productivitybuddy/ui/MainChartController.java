package com.example.productivitybuddy.ui;

import com.example.productivitybuddy.analytics.AnalyticsService;
import com.example.productivitybuddy.executor.FileExecutorService;
import com.example.productivitybuddy.main.DaemonThreadFactory;
import com.example.productivitybuddy.main.Main;
import com.example.productivitybuddy.model.ProcessInfo;
import com.example.productivitybuddy.registry.ProcessRegistry;
import javafx.application.Platform;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.chart.PieChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class MainChartController {

    @FXML private TableView<ProcessInfo> processTable;
    @FXML private TableColumn<ProcessInfo, String> colName;
    @FXML private TableColumn<ProcessInfo, Long>   colPid;
    @FXML private TableColumn<ProcessInfo, Double> colCpu;
    @FXML private TableColumn<ProcessInfo, Long>   colRam;
    @FXML private TableColumn<ProcessInfo, String> colCategory;
    @FXML private TableColumn<ProcessInfo, Long>   colTime;

    @FXML private PieChart pieChart;

    @FXML private Label labelWork;
    @FXML private Label labelFun;
    @FXML private Label labelOther;

    @FXML private Button btnSave;
    @FXML private Button btnLoad;
    @FXML private Button btnShutdown;

    private final ProcessRegistry registry = ProcessRegistry.getInstance();
    private final AnalyticsService analyticsService = AnalyticsService.getInstance();
    private final FileExecutorService fileExecutorService =
            FileExecutorService.getInstance();

    private ScheduledExecutorService uiRefreshScheduler;
    private final ObservableList<ProcessInfo> tableData =
            FXCollections.observableArrayList();

    @FXML
    public void initialize() {
        setupTableColumns();
        setupTableClickListener();
        processTable.setItems(tableData);
        startUiRefresh();
    }

    private void setupTableColumns() {
        colName.setCellValueFactory(cellData -> {
            ProcessInfo p = cellData.getValue();
            String display = (p.getAliasName() != null
                    && !p.getAliasName().equals(p.getOriginalName()))
                    ? p.getAliasName()
                    : p.getOriginalName();
            return new SimpleStringProperty(display);
        });

        colPid.setCellValueFactory(cellData ->
                new SimpleLongProperty(cellData.getValue().getPid()).asObject());

        colCpu.setCellValueFactory(cellData ->
                new SimpleDoubleProperty(
                        Math.round(cellData.getValue().getCpuUsage() * 100.0) / 100.0
                ).asObject());

        colRam.setCellValueFactory(cellData ->
                new SimpleLongProperty(
                        cellData.getValue().getRamUsageMB()).asObject());

        colCategory.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getCategory()));

        colTime.setCellValueFactory(cellData ->
                new SimpleLongProperty(
                        cellData.getValue().getAccumulatedTimeSeconds()).asObject());
    }

    private void setupTableClickListener() {
        processTable.setOnMouseClicked(event -> {
            if (event.getClickCount() == 1) {
                ProcessInfo selected =
                        processTable.getSelectionModel().getSelectedItem();
                if (selected != null) {
                    openProcessDetail(selected);
                }
            }
        });
    }

    private void startUiRefresh() {
        uiRefreshScheduler = Executors.newSingleThreadScheduledExecutor(
                new DaemonThreadFactory("MainChart-UIRefresh")
        );

        uiRefreshScheduler.scheduleAtFixedRate(
                new Runnable() {
                    @Override
                    public void run() {
                        List<ProcessInfo> processes = registry.getAllProcesses();
                        Map<String, Long> timeByCategory =
                                analyticsService.getTimeByCategory();

                        Platform.runLater(new Runnable() {
                            @Override
                            public void run() {
                                refreshTable(processes);
                                refreshPieChart(timeByCategory);
                                refreshCategoryLabels(timeByCategory);
                            }
                        });
                    }
                },
                0, 2, TimeUnit.SECONDS
        );
    }

    private void refreshTable(List<ProcessInfo> processes) {
        ProcessInfo selected =
                processTable.getSelectionModel().getSelectedItem();

        // Grupišemo po imenu — jedan red po imenu procesa
        Map<String, ProcessInfo> byName = new LinkedHashMap<>();
        Map<String, Long> totalTime = new LinkedHashMap<>();
        Map<String, Double> maxCpu = new LinkedHashMap<>();
        Map<String, Long> totalRam = new LinkedHashMap<>();

        for (ProcessInfo p : processes) {
            String name = p.getOriginalName();
            if (!byName.containsKey(name)) {
                byName.put(name, p);
                totalTime.put(name, p.getAccumulatedTimeSeconds());
                maxCpu.put(name, p.getCpuUsage());
                totalRam.put(name, p.getRamUsageMB());
            } else {
                totalTime.put(name,
                        totalTime.get(name) + p.getAccumulatedTimeSeconds());
                maxCpu.put(name,
                        Math.max(maxCpu.get(name), p.getCpuUsage()));
                totalRam.put(name,
                        totalRam.get(name) + p.getRamUsageMB());
            }
        }

        // Ažuriramo vrednosti na reprezentativnom objektu
        for (String name : byName.keySet()) {
            ProcessInfo rep = byName.get(name);
            rep.setCpuUsage(maxCpu.get(name));
            rep.setRamUsageMB(totalRam.get(name));
        }

        tableData.clear();
        tableData.addAll(byName.values());

        // Vraćamo selekciju
        if (selected != null) {
            for (ProcessInfo p : tableData) {
                if (p.getOriginalName().equals(selected.getOriginalName())) {
                    processTable.getSelectionModel().select(p);
                    break;
                }
            }
        }
    }

    private void refreshPieChart(Map<String, Long> timeByCategory) {
        ObservableList<PieChart.Data> pieData =
                FXCollections.observableArrayList();

        for (Map.Entry<String, Long> entry : timeByCategory.entrySet()) {
            // Preskačemo Uncategorized u grafikonu
            if (entry.getValue() > 0
                    && !entry.getKey().equals("Uncategorized")) {
                pieData.add(new PieChart.Data(
                        entry.getKey() + " ("
                                + formatTime(entry.getValue()) + ")",
                        entry.getValue()
                ));
            }
        }

        pieChart.setData(pieData);
    }

    private void refreshCategoryLabels(Map<String, Long> timeByCategory) {
        labelWork.setText(
                formatTime(timeByCategory.getOrDefault("Work", 0L)));
        labelFun.setText(
                formatTime(timeByCategory.getOrDefault("Fun", 0L)));
        labelOther.setText(
                formatTime(timeByCategory.getOrDefault("Other", 0L)));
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
    private void onSave() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Sačuvaj stanje");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("JSON fajlovi", "*.json"));
        fileChooser.setInitialFileName("process_info.json");

        Stage stage = (Stage) btnSave.getScene().getWindow();
        File file = fileChooser.showSaveDialog(stage);

        if (file != null) {
            fileExecutorService.saveToFileAsync(file.getAbsolutePath());
        }
    }

    @FXML
    private void onLoad() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Učitaj stanje");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("JSON fajlovi", "*.json"));

        Stage stage = (Stage) btnLoad.getScene().getWindow();
        File file = fileChooser.showOpenDialog(stage);

        if (file != null) {
            fileExecutorService.loadFromFileAsync(file.getAbsolutePath());
        }
    }

    @FXML
    private void onShutdown() {
        Stage stage = (Stage) btnShutdown.getScene().getWindow();
        stopUiRefresh();
        Main.getInstance().performShutdown(stage);
    }

    @FXML
    private void onDetailsWork() {
        openCategoryView("Work");
    }

    @FXML
    private void onDetailsFun() {
        openCategoryView("Fun");
    }

    @FXML
    private void onDetailsOther() {
        openCategoryView("Other");
    }

    private void openProcessDetail(ProcessInfo processInfo) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fxml/ProcessDetailView.fxml"));
            Scene scene = new Scene(loader.load());

            ProcessDetailController controller = loader.getController();
            controller.setProcess(processInfo);

            Stage stage = new Stage();
            stage.setTitle("Detalji: " + processInfo.getOriginalName());
            stage.setScene(scene);

            // Gasimo scheduler ako korisnik zatvori X dugmetom
            stage.setOnCloseRequest(event -> controller.stopUiRefresh());

            stage.show();

        } catch (Exception e) {
            System.err.println("Greška pri otvaranju ProcessDetailView: "
                    + e.getMessage());
        }
    }

    private void openCategoryView(String category) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fxml/CategoryView.fxml"));
            Scene scene = new Scene(loader.load());

            CategoryViewController controller = loader.getController();
            controller.setCategory(category);

            Stage stage = new Stage();
            stage.setTitle("Kategorija: " + category);
            stage.setScene(scene);

            // Gasimo scheduler ako korisnik zatvori X dugmetom
            stage.setOnCloseRequest(event -> controller.stopUiRefresh());

            stage.show();

        } catch (Exception e) {
            System.err.println("Greška pri otvaranju CategoryView: "
                    + e.getMessage());
        }
    }

    public void stopUiRefresh() {
        if (uiRefreshScheduler != null) {
            uiRefreshScheduler.shutdown();
        }
    }
}