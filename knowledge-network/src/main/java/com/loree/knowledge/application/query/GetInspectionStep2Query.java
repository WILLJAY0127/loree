package com.loree.knowledge.application.query;

import com.loree.shared.cqrs.Query;

import java.util.List;

/**
 * 巡检 Step2 查询（本周新增知识点的关联推荐对，对齐 API §S3.4
 * {@code GET /api/v1/inspections/step2}）。
 *
 * <p>无参：周界由服务端 {@code Clock} 推算；SQL 侧已过滤已关联对，保证返回的都是
 * 可新建关联的候选。
 */
public record GetInspectionStep2Query() implements Query<List<InspectionStep2Pair>> {}
