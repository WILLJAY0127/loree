package com.loree.knowledge.domain.inspection;

import com.loree.shared.domain.AggregateRoot;
import com.loree.shared.domain.DomainEvent;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * InspectionSession 聚合根（Event-Sourced，单例）。
 *
 * <h3>职责</h3>
 * 记录精神"周度知识巡检"的完成节奏，配合 {@code knowledge_network_stats.last_inspection_at}
 * 支持前端的 {@code GET /inspections/current} 查询。本聚合不保存步骤数据（Step1-4
 * 都是对读模型的实时查询），仅记录"哪一周已完成"。
 *
 * <h3>幂等</h3>
 * <ul>
 *   <li>同一 {@code weekOf} 多次 {@code complete} → 仅第一次 emit 事件，后续 no-op。
 *       避免前端误点击或重复请求造成 {@code last_inspection_at} 回退。</li>
 *   <li>不同 {@code weekOf}（通常自然推进到下周）→ emit 新事件，覆盖上一次的"当前周"。</li>
 * </ul>
 *
 * <h3>事件流</h3>
 * 单例聚合 {@link InspectionSessionId#SINGLETON} 的事件流按时间 append，重建时
 * {@link #lastCompletedWeek} 收敛为最后一次完成的 weekOf。
 */
public final class InspectionSession extends AggregateRoot<InspectionSessionId> {

    private LocalDate lastCompletedWeek; // null = 从未完成过巡检

    private InspectionSession(InspectionSessionId id) {
        super(id);
    }

    /**
     * 构造未初始化的单例聚合（无事件）。
     *
     * <p>首次加载时事件流为空，命令处理器拿到该空聚合后调用 {@link #complete} 产生首个事件，
     * 以 {@code expectedVersion=0} 写入事件存储。
     */
    public static InspectionSession emptySingleton() {
        return new InspectionSession(InspectionSessionId.SINGLETON);
    }

    /**
     * 从历史事件重建聚合状态。
     */
    public static InspectionSession reconstitute(List<? extends DomainEvent> history) {
        InspectionSession session = new InspectionSession(InspectionSessionId.SINGLETON);
        session.replayEvents(history);
        return session;
    }

    /**
     * 标记指定 {@code weekOf} 周的巡检已完成。若该周已完成则 no-op。
     *
     * @return true 表示产生了新事件；false 表示幂等跳过
     */
    public boolean complete(LocalDate weekOf) {
        Objects.requireNonNull(weekOf, "weekOf 不可为 null");
        if (weekOf.equals(this.lastCompletedWeek)) {
            return false;
        }
        raiseEvent(InspectionEvent.Completed.now(id(), weekOf));
        return true;
    }

    public LocalDate lastCompletedWeek() {
        return lastCompletedWeek;
    }

    public boolean isWeekCompleted(LocalDate weekOf) {
        return weekOf.equals(lastCompletedWeek);
    }

    @Override
    protected void applyEvent(DomainEvent event) {
        if (event instanceof InspectionEvent.Completed e) {
            this.lastCompletedWeek = e.weekOf();
            return;
        }
        throw new IllegalStateException(
                "InspectionSession 聚合不认识的事件：" + event.getClass().getName());
    }
}
