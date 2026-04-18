package com.loree.review.infrastructure.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CompleteReviewRequest(
        @NotBlank(message = "mastery 必填")
        String mastery,
        @Size(max = 200, message = "复习笔记最长 200 字")
        String note
) {
}
