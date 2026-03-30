package com.example.productivitybuddy.registry;

import com.example.productivitybuddy.executor.ProcessInfoDto;
import com.example.productivitybuddy.model.ProcessInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * KLJUČNA PROMENA: Mapa ima DVA nivoa:
 *   - nameMap: ime procesa → lista PID-ova (za chrome, svchost itd.)
 *   - processMap: "ime_PID" → ProcessInfo (jedinstven ključ)
 *
 * Kategorija/alias se čuva PO IMENU (kao što JSON zahteva),
 * ali se svaki proces prati zasebno po PID-u.
 */
public class ProcessRegistry {

    private static final ProcessRegistry INSTANCE = new ProcessRegistry();

    // Ključ: "ime_pid" npr. "chrome_62008"
    private final ConcurrentHashMap<String, ProcessInfo> processMap
            = new ConcurrentHashMap<>();

    // Ovo koristimo da svi "chrome" procesi dele istu kategoriju
    private final ConcurrentHashMap<String, String> categoryByName
            = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> aliasByName
            = new ConcurrentHashMap<>();

    //iz JSON
    private final ConcurrentHashMap<String, ProcessInfoDto> pendingMappings
            = new ConcurrentHashMap<>();

    private ProcessRegistry() {
    }

    public static ProcessRegistry getInstance() {
        return INSTANCE;
    }

    private String makeKey(String name, long pid) {
        return name + "_" + pid;
    }


    public ProcessInfo putIfAbsent(ProcessInfo processInfo) {
        String key = makeKey(processInfo.getOriginalName(), processInfo.getPid());

        String sharedCategory = categoryByName.get(processInfo.getOriginalName());
        String sharedAlias = aliasByName.get(processInfo.getOriginalName());

        if (sharedCategory != null) {
            processInfo.setCategory(sharedCategory);
        }
        if (sharedAlias != null) {
            processInfo.setAliasName(sharedAlias);
        }
        return processMap.putIfAbsent(key, processInfo);
    }


    public ProcessInfo getProcess(String name, long pid) {
        return processMap.get(makeKey(name, pid));
    }


    public ProcessInfo getProcess(String originalName) {
        for (ProcessInfo p : processMap.values()) {
            if (p.getOriginalName().equals(originalName)) {
                return p;
            }
        }
        return null;
    }

    public void removeProcess(String name, long pid) {
        processMap.remove(makeKey(name, pid));
    }
    //kopija
    public List<ProcessInfo> getAllProcesses() {
        return new ArrayList<>(processMap.values());
    }

    public int getProcessCount() {
        return processMap.size();
    }

   //svi chrome npr postaju work
    public void setCategoryForName(String name, String category) {
        categoryByName.put(name, category);

        for (ProcessInfo p : processMap.values()) {
            if (p.getOriginalName().equals(name)) {
                p.setCategory(category);
            }
        }
    }

    public void setAliasForName(String name, String alias) {
        aliasByName.put(name, alias);

        for (ProcessInfo p : processMap.values()) {
            if (p.getOriginalName().equals(name)) {
                p.setAliasName(alias);
            }
        }
    }


    public void addPendingMapping(String name, ProcessInfoDto dto) {
        pendingMappings.put(name, dto);

        if (dto.category != null) {
            categoryByName.put(name, dto.category);
        }
        if (dto.aliasName != null) {
            aliasByName.put(name, dto.aliasName);
        }
    }

    public ProcessInfoDto getPendingMapping(String name) {
        return pendingMappings.get(name);
    }

    public void removePendingMapping(String name) {
        pendingMappings.remove(name);
    }
}