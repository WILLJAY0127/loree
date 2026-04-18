package com.loree.review.infrastructure.web;

import com.loree.infra.web.ApiResponse;
import com.loree.review.application.command.CompleteReviewCommand;
import com.loree.review.application.command.CompleteReviewCommandHandler;
import com.loree.review.application.command.CompleteReviewResult;
import com.loree.review.application.query.GetReviewHistoryQuery;
import com.loree.review.application.query.GetReviewHistoryQueryHandler;
import com.loree.review.application.query.GetTodayReviewsQuery;
import com.loree.review.application.query.GetTodayReviewsQueryHandler;
import com.loree.review.application.query.ReviewHistoryPageView;
import com.loree.review.application.query.TodayReviewListView;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reviews")
@Tag(name = "Review（复习调度）", description = "ReviewScheduling BC — 今日复习 / 作答 / 历史")
public class ReviewController {

    private final GetTodayReviewsQueryHandler todayHandler;
    private final GetReviewHistoryQueryHandler historyHandler;
    private final CompleteReviewCommandHandler completeHandler;

    public ReviewController(GetTodayReviewsQueryHandler todayHandler,
                            GetReviewHistoryQueryHandler historyHandler,
                            CompleteReviewCommandHandler completeHandler) {
        this.todayHandler = todayHandler;
        this.historyHandler = historyHandler;
        this.completeHandler = completeHandler;
    }

    @GetMapping("/today")
    @RequireRole(Role.BODY)
    @Operation(summary = "今日复习列表", description = "P1→P2→P3，≤10 条；UTC 日期口径。")
    public ApiResponse<TodayReviewListView> today() {
        return ApiResponse.ok(todayHandler.handle(new GetTodayReviewsQuery()));
    }

    @PostMapping("/{scheduleId}/complete")
    @RequireRole(Role.BODY)
    @Operation(summary = "完成复习", description = "掌握度：会 / 模糊 / 不会；可选复习笔记。")
    public ApiResponse<CompleteReviewResult> complete(@PathVariable UUID scheduleId,
                                                      @Valid @RequestBody CompleteReviewRequest body) {
        CompleteReviewResult result = completeHandler.handle(
                new CompleteReviewCommand(scheduleId, body.mastery(), body.note()));
        return ApiResponse.ok(result);
    }

    @GetMapping("/history")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "复习历史", description = "支持按 knowledgeId / 日期区间筛选与分页。")
    public ApiResponse<ReviewHistoryPageView> history(
            @RequestParam(required = false) UUID knowledgeId,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(historyHandler.handle(
                new GetReviewHistoryQuery(knowledgeId, startDate, endDate, page, size)));
    }
}
