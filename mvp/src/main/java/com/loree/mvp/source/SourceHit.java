package com.loree.mvp.source;

/**
 * 素材搜索结果：只返回片段，不提供正文渲染或浏览页。
 */
public record SourceHit(
        long id,
        String path,
        String title,
        String excerpt,
        String tags
) {
}
