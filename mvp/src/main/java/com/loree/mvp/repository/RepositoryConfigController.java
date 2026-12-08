package com.loree.mvp.repository;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/repositories")
public class RepositoryConfigController {

    private final RepositoryConfigService service;

    public RepositoryConfigController(RepositoryConfigService service) {
        this.service = service;
    }

    @GetMapping
    public List<RepositoryConfig> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    public RepositoryConfig get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RepositoryConfig create(@Valid @RequestBody RepositoryConfigInput input) {
        return service.create(input);
    }

    @PutMapping("/{id}")
    public RepositoryConfig update(@PathVariable long id, @Valid @RequestBody RepositoryConfigInput input) {
        return service.update(id, input);
    }

    @PostMapping("/{id}/test")
    public ConnectionTestResult testConnection(@PathVariable long id) {
        return service.testConnection(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        service.delete(id);
    }
}
