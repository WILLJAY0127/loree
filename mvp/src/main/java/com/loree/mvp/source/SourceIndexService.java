package com.loree.mvp.source;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loree.mvp.repository.RepositoryConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 内部素材索引：只解析路径、标题、frontmatter、标签与短摘要，供摘录与来源引用。
 */
@Service
public class SourceIndexService {

    private static final Logger log = LoggerFactory.getLogger(SourceIndexService.class);
    private static final int EXCERPT_LENGTH = 300;
    private static final long MAX_FILE_BYTES = 2L * 1024 * 1024;

    private final SourceIndexRepository repository;
    private final ObjectMapper objectMapper;

    public SourceIndexService(SourceIndexRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public record IndexSummary(int added, int updated, int deleted) {
    }

    public IndexSummary rebuild(RepositoryConfig config, Path root) {
        if (!Files.isDirectory(root)) {
            throw new IllegalStateException("素材目录不存在：" + root);
        }
        Map<String, String> existing = repository.findHashes(config.id());
        Set<String> seen = new HashSet<>();
        int added = 0;
        int updated = 0;

        try (Stream<Path> stream = Files.walk(root)) {
            List<Path> files = stream.filter(Files::isRegularFile).toList();
            for (Path file : files) {
                String relative = root.relativize(file).toString().replace('\\', '/');
                if (!relative.toLowerCase().endsWith(".md") || relative.startsWith(".git/")) {
                    continue;
                }
                if (!matches(relative, config.sourceInclude(), true)
                        || matches(relative, config.sourceExclude(), false)) {
                    continue;
                }
                try {
                    long size = Files.size(file);
                    if (size > MAX_FILE_BYTES) {
                        continue;
                    }
                    byte[] bytes = Files.readAllBytes(file);
                    String hash = sha256(bytes);
                    seen.add(relative);
                    if (hash.equals(existing.get(relative))) {
                        continue;
                    }
                    indexFile(config.id(), relative, new String(bytes, StandardCharsets.UTF_8), hash, size);
                    if (existing.containsKey(relative)) {
                        updated++;
                    } else {
                        added++;
                    }
                } catch (IOException ex) {
                    log.warn("跳过无法读取的素材：{}（{}）", relative, ex.getMessage());
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("遍历素材目录失败：" + ex.getMessage(), ex);
        }

        List<String> removed = existing.keySet().stream().filter(path -> !seen.contains(path)).toList();
        repository.deleteByPaths(config.id(), removed);
        return new IndexSummary(added, updated, removed.size());
    }

    private void indexFile(long repositoryId, String path, String content, String hash, long size) {
        ParsedDocument document = parse(content, path);
        repository.upsert(repositoryId, truncate(path, 1000), truncate(document.title(), 500),
                document.frontmatterJson(), truncate(document.tags(), 1000),
                document.excerpt(), hash, size);
    }

    private ParsedDocument parse(String content, String path) {
        String frontmatter = null;
        String body = content;
        int firstLineEnd = content.indexOf('\n');
        if (content.startsWith("---") && firstLineEnd > 0) {
            int close = content.indexOf("\n---", firstLineEnd);
            if (close > 0) {
                frontmatter = content.substring(firstLineEnd + 1, close);
                int bodyStart = close + 4;
                if (bodyStart < content.length() && content.charAt(bodyStart) == '\n') {
                    bodyStart++;
                }
                body = content.substring(Math.min(bodyStart, content.length()));
            }
        }

        Map<String, String> metadata = parseFrontmatter(frontmatter);
        String title = metadata.get("title");
        if (title == null || title.isBlank()) {
            title = firstHeading(body);
        }
        if (title == null || title.isBlank()) {
            String fileName = path.substring(path.lastIndexOf('/') + 1);
            title = fileName.toLowerCase().endsWith(".md")
                    ? fileName.substring(0, fileName.length() - 3)
                    : fileName;
        }

        String tags = metadata.getOrDefault("tags", metadata.get("tag"));
        tags = tags == null ? "" : tags.trim();
        return new ParsedDocument(title.trim(), tags, toJson(metadata), excerpt(body));
    }

    private static Map<String, String> parseFrontmatter(String frontmatter) {
        Map<String, String> metadata = new LinkedHashMap<>();
        if (frontmatter == null) {
            return metadata;
        }
        for (String line : frontmatter.split("\n")) {
            int colon = line.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String key = line.substring(0, colon).trim();
            String value = line.substring(colon + 1).trim();
            if (value.startsWith("[") && value.endsWith("]")) {
                value = value.substring(1, value.length() - 1).trim();
            }
            if (value.length() >= 2
                    && ((value.startsWith("\"") && value.endsWith("\""))
                    || (value.startsWith("'") && value.endsWith("'")))) {
                value = value.substring(1, value.length() - 1);
            }
            metadata.put(key, value);
        }
        return metadata;
    }

    private static String firstHeading(String body) {
        for (String line : body.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("# ")) {
                return trimmed.substring(2).trim();
            }
        }
        return null;
    }

    private static String excerpt(String body) {
        String text = body.replaceAll("\\s+", " ").trim();
        return text.length() <= EXCERPT_LENGTH ? text : text.substring(0, EXCERPT_LENGTH) + "…";
    }

    private String toJson(Map<String, String> metadata) {
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private static boolean matches(String relativePath, String spec, boolean blankMeansAll) {
        if (spec == null || spec.isBlank()) {
            return blankMeansAll;
        }
        for (String raw : spec.split("[,\\n]")) {
            String pattern = raw.trim();
            if (pattern.isEmpty()) {
                continue;
            }
            if (pattern.endsWith("/**")) {
                String prefix = pattern.substring(0, pattern.length() - 3);
                if (relativePath.equals(prefix) || relativePath.startsWith(prefix + "/")) {
                    return true;
                }
                continue;
            }
            if (globMatches(pattern, relativePath)) {
                return true;
            }
            if (pattern.startsWith("**/") && globMatches(pattern.substring(3), relativePath)) {
                return true;
            }
        }
        return false;
    }

    private static boolean globMatches(String pattern, String relativePath) {
        PathMatcher matcher = FileSystems.getDefault().getPathMatcher("glob:" + pattern);
        return matcher.matches(Path.of(relativePath));
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前 JVM 不支持 SHA-256", ex);
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record ParsedDocument(String title, String tags, String frontmatterJson, String excerpt) {
    }
}
