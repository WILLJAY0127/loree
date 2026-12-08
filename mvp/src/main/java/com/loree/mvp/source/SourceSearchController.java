package com.loree.mvp.source;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class SourceSearchController {

    private final SourceSearchService service;

    public SourceSearchController(SourceSearchService service) {
        this.service = service;
    }

    @GetMapping("/api/projects/{projectId}/sources")
    public List<SourceHit> search(@PathVariable long projectId,
                                  @RequestParam(name = "q", defaultValue = "") String query) {
        return service.search(projectId, query.trim());
    }
}
