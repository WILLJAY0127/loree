package com.loree.mvp.repository;

import java.time.Instant;

/**
 * Git 知识库接入配置（只读素材源）。
 */
public record RepositoryConfig(
        long id,
        String name,
        String url,
        String branch,
        String localPath,
        String sourceInclude,
        String sourceExclude,
        boolean enabled,
        Instant lastSyncAt,
        String lastCommit,
        Instant createdAt,
        Instant updatedAt
) {
}
