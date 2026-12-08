package com.loree.mvp.sync;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/repositories/{repositoryId}")
public class SyncController {

    private final SyncService syncService;

    public SyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    @PostMapping("/sync")
    public SyncRun sync(@PathVariable long repositoryId) {
        return syncService.sync(repositoryId);
    }

    @GetMapping("/sync-runs")
    public List<SyncRun> recent(@PathVariable long repositoryId,
                                @RequestParam(defaultValue = "20") int limit) {
        return syncService.recent(repositoryId, limit);
    }
}
