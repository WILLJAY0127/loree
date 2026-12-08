package com.loree.mvp.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

/**
 * MVP 运行参数。
 */
@ConfigurationProperties(prefix = "loree")
public class LoreeProperties {

    /** 全站访问口令；生产环境必须通过环境变量覆盖。 */
    private String accessPassword = "loree-dev";

    /** 仓库 clone 的默认根目录。 */
    private Path workDir = Path.of("./data/repositories");

    public String getAccessPassword() {
        return accessPassword;
    }

    public void setAccessPassword(String accessPassword) {
        this.accessPassword = accessPassword;
    }

    public Path getWorkDir() {
        return workDir;
    }

    public void setWorkDir(Path workDir) {
        this.workDir = workDir;
    }
}
