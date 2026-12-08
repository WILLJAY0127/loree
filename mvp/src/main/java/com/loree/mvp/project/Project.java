package com.loree.mvp.project;

import java.time.Instant;

/**
 * 项目容器：任务、复习、成果都挂在项目下。
 */
public record Project(
        long id,
        String name,
        String goal,
        Long repositoryId,
        String sourceRoot,
        boolean enableReview,
        boolean enableReport,
        boolean enablePortfolio,
        String status,
        Instant createdAt,
        Instant updatedAt,
        long openTaskCount,
        Instant lastOutcomeAt,
        long dueReviewCount
) {
}
