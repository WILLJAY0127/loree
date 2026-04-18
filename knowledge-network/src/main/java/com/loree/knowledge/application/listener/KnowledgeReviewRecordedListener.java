package com.loree.knowledge.application.listener;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loree.knowledge.infrastructure.projection.KnowledgeViewRepository;
import com.loree.shared.integration.KnowledgeReviewRecordedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;

/**
 * M3 → M2：将复习作答摘要追加到 {@code knowledge_detail_view.review_notes}。
 */
@Component
public class KnowledgeReviewRecordedListener {

    private final KnowledgeViewRepository knowledgeViews;
    private final ObjectMapper objectMapper;

    public KnowledgeReviewRecordedListener(KnowledgeViewRepository knowledgeViews,
                                           ObjectMapper objectMapper) {
        this.knowledgeViews = knowledgeViews;
        this.objectMapper = objectMapper;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(KnowledgeReviewRecordedEvent event) {
        try {
            List<Map<String, String>> fragment = List.of(Map.of(
                    "date", event.reviewDate().toString(),
                    "mastery", event.masteryLabel(),
                    "note", event.note()));
            String json = objectMapper.writeValueAsString(fragment);
            knowledgeViews.appendReviewNotesJsonFragment(event.knowledgeId(), json, event.occurredAt());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("复习笔记 JSON 序列化失败", e);
        }
    }
}
