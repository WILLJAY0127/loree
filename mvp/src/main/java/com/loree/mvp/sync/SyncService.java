package com.loree.mvp.sync;

import com.loree.mvp.common.NotFoundException;
import com.loree.mvp.repository.RepositoryConfig;
import com.loree.mvp.repository.RepositoryConfigRepository;
import com.loree.mvp.source.SourceIndexService;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 同步调度：git 拉取 → 重建素材索引 → 记录结果。失败不影响已有数据。
 */
@Service
public class SyncService {

    private static final Map<Long, ReentrantLock> LOCKS = new ConcurrentHashMap<>();

    private final RepositoryConfigRepository repositoryConfigRepository;
    private final GitSyncService gitSyncService;
    private final SourceIndexService sourceIndexService;
    private final SyncRunRepository syncRunRepository;
    private final Clock clock;

    public SyncService(RepositoryConfigRepository repositoryConfigRepository,
                       GitSyncService gitSyncService,
                       SourceIndexService sourceIndexService,
                       SyncRunRepository syncRunRepository,
                       Clock clock) {
        this.repositoryConfigRepository = repositoryConfigRepository;
        this.gitSyncService = gitSyncService;
        this.sourceIndexService = sourceIndexService;
        this.syncRunRepository = syncRunRepository;
        this.clock = clock;
    }

    public SyncRun sync(long repositoryId) {
        RepositoryConfig config = repositoryConfigRepository.findById(repositoryId)
                .orElseThrow(() -> new NotFoundException("仓库不存在：" + repositoryId));
        if (!config.enabled()) {
            throw new IllegalStateException("仓库已停用，无法同步");
        }

        ReentrantLock lock = LOCKS.computeIfAbsent(repositoryId, ignored -> new ReentrantLock());
        if (!lock.tryLock()) {
            throw new IllegalStateException("该仓库正在同步，请稍后再试");
        }
        try {
            long runId = syncRunRepository.start(repositoryId);
            try {
                Path target = gitSyncService.resolveTarget(config);
                String commit = gitSyncService.sync(config, target);
                SourceIndexService.IndexSummary summary = sourceIndexService.rebuild(config, target);
                Instant now = clock.instant();
                repositoryConfigRepository.updateSyncResult(repositoryId, commit, now);
                syncRunRepository.finish(runId, "SUCCESS", commit,
                        summary.added(), summary.updated(), summary.deleted(), null);
            } catch (RuntimeException ex) {
                syncRunRepository.finish(runId, "FAILED", null, 0, 0, 0, truncate(ex.getMessage()));
            }
            return syncRunRepository.findById(runId)
                    .orElseThrow(() -> new IllegalStateException("同步记录丢失"));
        } finally {
            lock.unlock();
        }
    }

    public List<SyncRun> recent(long repositoryId, int limit) {
        int bounded = Math.max(1, Math.min(limit, 100));
        return syncRunRepository.findRecent(repositoryId, bounded);
    }

    private static String truncate(String value) {
        if (value == null) {
            return "未知错误";
        }
        return value.length() <= 1000 ? value : value.substring(0, 1000) + "…";
    }
}
