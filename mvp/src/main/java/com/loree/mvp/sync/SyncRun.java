package com.loree.mvp.sync;

import java.time.Instant;

/**
 * 一次同步结果。
 */
public record SyncRun(
        long id,
        long repositoryId,
        Instant startedAt,
        Instant finishedAt,
        String status,
        String commitHash,
        int added,
        int updated,
        int deleted,
        String error
) {
}
