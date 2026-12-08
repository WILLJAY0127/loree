package com.loree.mvp.project;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 项目创建/更新入参。布尔开关为 null 时：创建取默认值，更新保持原值。
 */
public record ProjectInput(
        @NotBlank(message = "项目名称不能为空")
        @Size(max = 120, message = "项目名称不能超过 120 个字符")
        String name,
        String goal,
        Long repositoryId,
        String sourceRoot,
        Boolean enableReview,
        Boolean enableReport,
        Boolean enablePortfolio
) {
}
