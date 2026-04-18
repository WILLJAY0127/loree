package com.loree.knowledge.application.query;

import com.loree.shared.cqrs.Query;

import java.util.List;

/**
 * 巡检 Step1 查询（本周新增知识点，对齐 API §S3.4 {@code GET /api/v1/inspections/step1}）。
 *
 * <p>无参：周界由服务端 {@code Clock} 推算。返回列表按 {@code created_at DESC} 排序。
 */
public record GetInspectionStep1Query() implements Query<List<InspectionStep1Item>> {}
