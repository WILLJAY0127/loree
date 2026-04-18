package com.loree.review.infrastructure.web;

import com.loree.infra.web.ApiError;
import com.loree.infra.web.ErrorCode;
import com.loree.review.domain.schedule.ReviewAlreadyCompletedTodayException;
import com.loree.review.domain.schedule.ReviewNotYetDueException;
import com.loree.review.domain.schedule.ReviewScheduleNotFoundException;
import com.loree.review.domain.schedule.ReviewScheduleStateException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ReviewExceptionHandler {

    @ExceptionHandler(ReviewScheduleNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(ReviewScheduleNotFoundException ex) {
        return build(ErrorCode.REVIEW_SCHEDULE_NOT_FOUND, ex.getMessage(), null);
    }

    @ExceptionHandler(ReviewNotYetDueException.class)
    public ResponseEntity<ApiError> handleNotYetDue(ReviewNotYetDueException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("reason", "NOT_YET_DUE");
        return build(ErrorCode.REVIEW_NOT_YET_DUE, ex.getMessage(), detail);
    }

    @ExceptionHandler(ReviewAlreadyCompletedTodayException.class)
    public ResponseEntity<ApiError> handleAlreadyDone(ReviewAlreadyCompletedTodayException ex) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("reason", "ALREADY_COMPLETED_TODAY");
        return build(ErrorCode.REVIEW_ALREADY_COMPLETED_TODAY, ex.getMessage(), detail);
    }

    @ExceptionHandler(ReviewScheduleStateException.class)
    public ResponseEntity<ApiError> handleState(ReviewScheduleStateException ex) {
        return build(ErrorCode.DOMAIN_RULE_VIOLATION, ex.getMessage(), null);
    }

    private ResponseEntity<ApiError> build(ErrorCode code, String message, Map<String, Object> detail) {
        ApiError body = ApiError.of(code, message, detail);
        return ResponseEntity.status(code.httpStatus()).body(body);
    }
}
