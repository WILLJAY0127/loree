package com.loree.knowledge.application.listener;

import com.loree.knowledge.application.command.EditKnowledgePriorityCommand;
import com.loree.knowledge.application.command.EditKnowledgePriorityCommandHandler;
import com.loree.knowledge.domain.knowledge.Priority;
import com.loree.knowledge.domain.knowledge.PriorityChangeSource;
import com.loree.shared.integration.KnowledgePriorityAutoAdjustRequested;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * M3 → M2：掌握度联动自动调档（{@code PriorityChangeSource#AUTO}，避免 M3 循环订阅）。
 */
@Component
public class KnowledgePriorityAutoAdjustListener {

    private final EditKnowledgePriorityCommandHandler editPriorityHandler;

    public KnowledgePriorityAutoAdjustListener(EditKnowledgePriorityCommandHandler editPriorityHandler) {
        this.editPriorityHandler = editPriorityHandler;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(KnowledgePriorityAutoAdjustRequested event) {
        editPriorityHandler.handle(new EditKnowledgePriorityCommand(
                event.knowledgeId(),
                Priority.of(event.newPriority()),
                PriorityChangeSource.AUTO));
    }
}
