package com.loree.mvp.sync;

import com.loree.mvp.config.LoreeProperties;
import com.loree.mvp.repository.RepositoryConfig;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * 只读同步 Git 仓库：首次 clone，之后 fetch + reset，不在仓库内留下本地修改。
 */
@Service
public class GitSyncService {

    private static final Duration TIMEOUT = Duration.ofMinutes(10);

    private final LoreeProperties properties;

    public GitSyncService(LoreeProperties properties) {
        this.properties = properties;
    }

    public Path resolveTarget(RepositoryConfig config) {
        if (config.localPath() != null && !config.localPath().isBlank()) {
            return Path.of(config.localPath()).toAbsolutePath().normalize();
        }
        Path base = properties.getWorkDir().toAbsolutePath().normalize();
        return base.resolve(sanitizeName(config));
    }

    public String testConnection(RepositoryConfig config) {
        try {
            String output = git("git", "ls-remote", "--heads", config.url(), config.branch());
            if (output.isBlank()) {
                throw new IllegalStateException("远程分支不存在：" + config.branch());
            }
            return output.lines().findFirst().orElseThrow().split("\\s+")[0];
        } catch (IOException ex) {
            throw new IllegalStateException("连接仓库失败：" + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("连接测试被中断");
        }
    }

    public String sync(RepositoryConfig config, Path target) {        try {
            if (Files.isDirectory(target.resolve(".git"))) {
                git("git", "-C", target.toString(), "fetch", "--prune", "origin");
                git("git", "-C", target.toString(), "reset", "--hard", "origin/" + config.branch());
                git("git", "-C", target.toString(), "clean", "-fd");
            } else {
                if (Files.exists(target)) {
                    throw new IllegalStateException("目标目录已存在且不是 Git 仓库：" + target);
                }
                Path parent = target.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                git("git", "clone", "--branch", config.branch(), "--single-branch",
                        config.url(), target.toString());
            }
            return git("git", "-C", target.toString(), "rev-parse", "HEAD").trim();
        } catch (IOException ex) {
            throw new IllegalStateException("执行 git 失败：" + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("同步被中断");
        }
    }

    private String git(String... command) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        builder.environment().put("GIT_TERMINAL_PROMPT", "0");
        Process process = builder.start();
        String output;
        try (InputStream input = process.getInputStream()) {
            output = new String(input.readAllBytes(), StandardCharsets.UTF_8).trim();
        }
        if (!process.waitFor(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IllegalStateException("git 命令超时");
        }
        int exitCode = process.exitValue();
        if (exitCode != 0) {
            throw new IllegalStateException("git 命令失败（退出码 " + exitCode + "）：" + truncate(output, 800));
        }
        return output;
    }

    private static String sanitizeName(RepositoryConfig config) {
        String base = config.name().replaceAll("[^A-Za-z0-9._-]", "_");
        return base.isBlank() ? "repo-" + config.id() : base;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max) + "…";
    }
}
