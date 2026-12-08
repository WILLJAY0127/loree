package com.loree.mvp.repository;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 仓库配置入参。include/exclude 以逗号或换行分隔，支持 {@code **} 通配。
 */
public record RepositoryConfigInput(
        @NotBlank(message = "仓库名称不能为空")
        @Size(max = 120, message = "仓库名称不能超过 120 个字符")
        String name,
        @NotBlank(message = "仓库地址不能为空")
        @Size(max = 1000, message = "仓库地址过长")
        String url,
        String branch,
        String localPath,
        String sourceInclude,
        String sourceExclude,
        Boolean enabled
) {
}
