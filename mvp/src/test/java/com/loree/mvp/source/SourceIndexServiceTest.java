package com.loree.mvp.source;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.loree.mvp.repository.RepositoryConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SourceIndexServiceTest {

    @TempDir
    Path root;

    private final SourceIndexRepository repository = mock(SourceIndexRepository.class);
    private final SourceIndexService service = new SourceIndexService(repository, new ObjectMapper());

    @Test
    void indexesMarkdownWithFrontmatter() throws Exception {
        Files.writeString(root.resolve("a.md"), """
                ---
                title: 标题A
                tags: [x, y]
                ---
                # 小标题
                正文内容
                """);
        when(repository.findHashes(1L)).thenReturn(Map.of());

        SourceIndexService.IndexSummary summary = service.rebuild(config(null, null), root);

        assertThat(summary.added()).isEqualTo(1);
        assertThat(summary.updated()).isZero();
        assertThat(summary.deleted()).isZero();
        verify(repository).upsert(eq(1L), eq("a.md"), eq("标题A"), anyString(),
                eq("x, y"), contains("正文内容"), anyString(), anyLong());
    }

    @Test
    void removesIndexEntriesThatNoLongerExist() throws Exception {
        Files.writeString(root.resolve("a.md"), "# A");
        when(repository.findHashes(1L)).thenReturn(Map.of("gone.md", "old-hash"));

        SourceIndexService.IndexSummary summary = service.rebuild(config(null, null), root);

        assertThat(summary.deleted()).isEqualTo(1);
        verify(repository).deleteByPaths(1L, List.of("gone.md"));
    }

    @Test
    void skipsFilesOutsideIncludePatterns() throws Exception {
        Files.createDirectories(root.resolve("other"));
        Files.writeString(root.resolve("other/b.md"), "# B");
        when(repository.findHashes(1L)).thenReturn(Map.of());

        SourceIndexService.IndexSummary summary = service.rebuild(config("MY/**", null), root);

        assertThat(summary.added()).isZero();
    }

    private static RepositoryConfig config(String include, String exclude) {
        return new RepositoryConfig(1L, "demo", "https://example.com/repo.git", "main",
                null, include, exclude, true, null, null, null, null);
    }
}
