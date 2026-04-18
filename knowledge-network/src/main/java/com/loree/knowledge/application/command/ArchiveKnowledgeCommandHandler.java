package com.loree.knowledge.application.command;

import com.loree.knowledge.domain.knowledge.Knowledge;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.stereotype.Component;

@Component
public class ArchiveKnowledgeCommandHandler
        extends AbstractKnowledgeModifyCommandHandler<ArchiveKnowledgeCommand> {

    public ArchiveKnowledgeCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Knowledge knowledge, ArchiveKnowledgeCommand command) {
        knowledge.archive();
    }
}
