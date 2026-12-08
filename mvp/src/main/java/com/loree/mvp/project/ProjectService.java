package com.loree.mvp.project;

import com.loree.mvp.common.NotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProjectService {

    private final ProjectRepository repository;

    public ProjectService(ProjectRepository repository) {
        this.repository = repository;
    }

    public List<Project> list(boolean includeArchived) {
        return repository.findAll(includeArchived);
    }

    public Project get(long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("项目不存在：" + id));
    }

    public Project create(ProjectInput input) {
        boolean review = input.enableReview() == null || input.enableReview();
        boolean report = Boolean.TRUE.equals(input.enableReport());
        boolean portfolio = Boolean.TRUE.equals(input.enablePortfolio());
        long id = repository.insert(input, review, report, portfolio);
        return get(id);
    }

    public Project update(long id, ProjectInput input) {
        if (!repository.update(id, input)) {
            throw new NotFoundException("项目不存在：" + id);
        }
        return get(id);
    }

    public Project archive(long id) {
        if (!repository.updateStatus(id, "ARCHIVED")) {
            throw new NotFoundException("项目不存在：" + id);
        }
        return get(id);
    }

    public Project restore(long id) {
        if (!repository.updateStatus(id, "ACTIVE")) {
            throw new NotFoundException("项目不存在：" + id);
        }
        return get(id);
    }
}
