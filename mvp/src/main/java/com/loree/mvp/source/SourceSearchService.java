package com.loree.mvp.source;

import com.loree.mvp.common.NotFoundException;
import com.loree.mvp.project.Project;
import com.loree.mvp.project.ProjectRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SourceSearchService {

    private static final int DEFAULT_LIMIT = 20;

    private final ProjectRepository projectRepository;
    private final SourceIndexRepository sourceIndexRepository;

    public SourceSearchService(ProjectRepository projectRepository,
                               SourceIndexRepository sourceIndexRepository) {
        this.projectRepository = projectRepository;
        this.sourceIndexRepository = sourceIndexRepository;
    }

    public List<SourceHit> search(long projectId, String query) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("项目不存在：" + projectId));
        if (project.repositoryId() == null) {
            return List.of();
        }
        return sourceIndexRepository.search(project.repositoryId(), project.sourceRoot(), query, DEFAULT_LIMIT);
    }
}
