package com.loree.mvp.repository;

import com.loree.mvp.common.NotFoundException;
import com.loree.mvp.sync.GitSyncService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RepositoryConfigService {

    private final RepositoryConfigRepository repository;
    private final GitSyncService gitSyncService;

    public RepositoryConfigService(RepositoryConfigRepository repository, GitSyncService gitSyncService) {
        this.repository = repository;
        this.gitSyncService = gitSyncService;
    }

    public List<RepositoryConfig> list() {
        return repository.findAll();
    }

    public RepositoryConfig get(long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("仓库不存在：" + id));
    }

    public RepositoryConfig create(RepositoryConfigInput input) {
        boolean enabled = input.enabled() == null || input.enabled();
        long id = repository.insert(input, enabled);
        return get(id);
    }

    public RepositoryConfig update(long id, RepositoryConfigInput input) {
        if (!repository.update(id, input)) {
            throw new NotFoundException("仓库不存在：" + id);
        }
        return get(id);
    }

    public ConnectionTestResult testConnection(long id) {
        RepositoryConfig config = get(id);
        try {
            return new ConnectionTestResult(true, gitSyncService.testConnection(config), null);
        } catch (RuntimeException ex) {
            return new ConnectionTestResult(false, null, ex.getMessage());
        }
    }

    public void delete(long id) {
        RepositoryConfig config = get(id);
        long bound = repository.countActiveProjects(config.id());
        if (bound > 0) {
            throw new IllegalStateException("仓库仍被 " + bound + " 个进行中项目使用，请先解除绑定");
        }
        repository.delete(id);
    }
}
