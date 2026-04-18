package com.loree.knowledge.application.command;

import com.loree.knowledge.domain.knowledge.Knowledge;
import com.loree.knowledge.domain.knowledge.KnowledgeContent;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.stereotype.Component;

@Component
public class EditKnowledgeContentCommandHandler
        extends AbstractKnowledgeModifyCommandHandler<EditKnowledgeContentCommand> {

    public EditKnowledgeContentCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Knowledge knowledge, EditKnowledgeContentCommand command) {
        knowledge.changeContent(KnowledgeContent.of(command.newContent()));
    }
}
