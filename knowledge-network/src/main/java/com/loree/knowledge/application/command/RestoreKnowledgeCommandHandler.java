package com.loree.knowledge.application.command;

import com.loree.knowledge.domain.knowledge.Knowledge;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.stereotype.Component;

@Component
public class RestoreKnowledgeCommandHandler
        extends AbstractKnowledgeModifyCommandHandler<RestoreKnowledgeCommand> {

    public RestoreKnowledgeCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Knowledge knowledge, RestoreKnowledgeCommand command) {
        knowledge.restore();
    }
}
