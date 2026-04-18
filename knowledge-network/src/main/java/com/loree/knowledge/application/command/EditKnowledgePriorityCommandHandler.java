package com.loree.knowledge.application.command;

import com.loree.knowledge.domain.knowledge.Knowledge;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.stereotype.Component;

@Component
public class EditKnowledgePriorityCommandHandler
        extends AbstractKnowledgeModifyCommandHandler<EditKnowledgePriorityCommand> {

    public EditKnowledgePriorityCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Knowledge knowledge, EditKnowledgePriorityCommand command) {
        knowledge.changePriority(command.newPriority(), command.source());
    }
}
