package com.loree.knowledge.domain.inspection;

import java.util.Objects;
import java.util.UUID;

/**
 * InspectionSession 聚合根强类型 ID。
 *
 * <h3>单例聚合</h3>
 * 本系统为单用户 P0，巡检事件流在全局唯一流中追加，因此本 ID 固定为
 * {@link #SINGLETON}。未来若引入多用户，只需把 {@code SINGLETON} 换成
 * 按用户散列的 UUID 即可，其他层不用改。
 */
public record InspectionSessionId(UUID value) {

    /** 全局唯一的单例聚合 ID（v5 namespace UUID，基于字符串派生保持幂等）。 */
    public static final InspectionSessionId SINGLETON =
            new InspectionSessionId(UUID.fromString("00000000-0000-0000-0000-0000000e7a10"));

    public InspectionSessionId {
        Objects.requireNonNull(value, "InspectionSessionId value 不可为 null");
    }
}
