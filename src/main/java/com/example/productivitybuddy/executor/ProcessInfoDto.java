package com.example.productivitybuddy.executor;

public class ProcessInfoDto {

    public String originalName;
    public String aliasName;
    public String category;
    public boolean isTrackingFreezed;
    public long totalTimeSeconds;

    // Prazan konstruktor potreban Gson-u
    public ProcessInfoDto() {
    }

    public ProcessInfoDto(String originalName, String aliasName,
                          String category, boolean isTrackingFreezed,
                          long totalTimeSeconds) {
        this.originalName = originalName;
        this.aliasName = aliasName;
        this.category = category;
        this.isTrackingFreezed = isTrackingFreezed;
        this.totalTimeSeconds = totalTimeSeconds;
    }
}