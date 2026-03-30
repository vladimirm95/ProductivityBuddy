package com.example.productivitybuddy.executor;

import java.util.List;
import java.util.ArrayList;

/**
 * Wrapper klasa koja odgovara JSON strukturi:
 * {
 *   "processes": [ ... ]
 * }
 */
public class ProcessInfoListWrapper {

    public List<ProcessInfoDto> processes;

    public ProcessInfoListWrapper() {
        this.processes = new ArrayList<>();
    }

    public ProcessInfoListWrapper(List<ProcessInfoDto> processes) {
        this.processes = processes;
    }
}