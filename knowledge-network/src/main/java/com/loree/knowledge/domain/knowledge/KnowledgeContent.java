package com.loree.knowledge.domain.knowledge;

import com.loree.shared.domain.ValueObject;

/**
 * 知识点内容摘要值对象。
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>非 null、去首尾空白后非空</li>
 *   <li>字符长度 &le; {@value #MAX_LENGTH}（与 API 接口契约一致，
 *       数据库侧 {@code knowledge_list_view.content} 用 TEXT 不做硬截）</li>
 * </ul>
 *
 * <p>产品建议"短摘要 + 关键公式 / 代码片段"结构，不强制；保证长度边界即可。
 * 未来若拆分 summary / body 两字段，可新增 VO 不影响本类。
 */
public record KnowledgeContent(String value) implements ValueObject {

    public static final int MAX_LENGTH = 10000;

    public KnowledgeContent {
        if (value == null) {
            throw new IllegalArgumentException("知识点内容不可为 null");
        }
        value = value.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("知识点内容不可为空白");
        }
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "知识点内容长度不可超过 %d（当前 %d）".formatted(MAX_LENGTH, value.length()));
        }
    }

    public static KnowledgeContent of(String raw) {
        return new KnowledgeContent(raw);
    }

    /**
     * 截取前 n 个字符用于列表 / 关联预览展示（不修改 value 自身）。
     */
    public String preview(int maxChars) {
        if (maxChars <= 0) {
            throw new IllegalArgumentException("preview maxChars 必须 > 0");
        }
        return value.length() <= maxChars ? value : value.substring(0, maxChars);
    }

    @Override
    public String toString() {
        return value;
    }
}
