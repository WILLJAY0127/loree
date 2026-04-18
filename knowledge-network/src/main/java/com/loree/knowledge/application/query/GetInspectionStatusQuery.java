package com.loree.knowledge.application.query;

import com.loree.shared.cqrs.Query;

/**
 * 读当前巡检状态（对齐 API 接口设计文档 §S3.4 {@code GET /api/v1/inspections/current}）。
 *
 * <p>无参查询：周界由服务端 {@code Clock} 统一推算（UTC + ISO 周一）。
 */
public record GetInspectionStatusQuery() implements Query<InspectionStatusView> {}
