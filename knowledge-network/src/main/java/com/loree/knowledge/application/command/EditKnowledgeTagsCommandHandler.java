package com.loree.knowledge.application.command;

import com.loree.knowledge.domain.knowledge.Knowledge;
import com.loree.knowledge.domain.knowledge.TagSet;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.stereotype.Component;

@Component
public class EditKnowledgeTagsCommandHandler
        extends AbstractKnowledgeModifyCommandHandler<EditKnowledgeTagsCommand> {

    public EditKnowledgeTagsCommandHandler(EventStore eventStore) {
        super(eventStore);
    }

    @Override
    protected void executeCommand(Knowledge knowledge, EditKnowledgeTagsCommand command) {
        knowledge.changeTags(TagSet.of(command.tagNames()));
    }
}
