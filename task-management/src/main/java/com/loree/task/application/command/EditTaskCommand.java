package com.loree.task.application.command;

import java.time.Instant;
import java.util.UUID;

/**
 * 编辑任务命令（对齐 API 接口设计文档 §S2.3 {@code PUT /api/v1/tasks/{taskId}}）。
 *
 * <h3>语义</h3>
 * <ul>
 *   <li><b>仅 TODO 态可编辑</b>：由 {@code EditTaskCommandHandler} 显式校验；
 *       非 TODO 抛 {@code TaskNotEditableException} → 40904</li>
 *   <li><b>字段全部可选</b>（{@code Partial<CreateTaskBody>}）：{@code null} 表示
 *       「该字段不更新」；非 {@code null} 表示「替换为这个值」</li>
 *   <li><b>{@code dueAt} 的特殊语义</b>：本命令一律按「{@code null} = 不更新」处理；
 *       「清空截止时间」需要独立命令或将来扩展显式 sentinel，避免 {@code null} 二义性</li>
 *   <li><b>{@code subModule}</b>：与 dueAt 同样按「{@code null} = 不更新」处理；
 *       传空白字符串则交给聚合 {@code changeSubModule} 做 trim → 空白视同清空</li>
 * </ul>
 *
 * <h3>时间值</h3>
 * 若 {@code dueAt != null}，handler 会校验 {@code dueAt > now}；过去时间抛
 * {@link com.loree.task.domain.task.DueAtInPastException} → 40002，与创建时一致。
 */
public record EditTaskCommand(
        UUID taskId,
        String title,
        Integer estimatedMinutes,
        String acceptanceCriteria,
        String subModule,
        Instant dueAt
) implements TaskCommand {

    public EditTaskCommand {
        if (taskId == null) {
            throw new IllegalArgumentException("EditTaskCommand.taskId 不可为 null");
        }
    }
}
