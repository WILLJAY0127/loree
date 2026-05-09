package com.loree.platform;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserSettingService {

    private final UserSettingJdbcRepository repository;

    public UserSettingService(UserSettingJdbcRepository repository) {
        this.repository = repository;
    }

    public UserSettingsView get() {
        return repository.load()
                .map(r -> new UserSettingsView(r.retroEnabled(), r.statsEnabled(), r.inspectionDay()))
                .orElseGet(UserSettingsView::defaults);
    }

    @Transactional
    public void merge(UpdateUserSettingsRequest body) {
        UserSettingRow current = repository.load()
                .orElseThrow(() -> new IllegalStateException("user_setting 缺失，请检查 Flyway V10"));

        boolean retro = body.retroEnabled() != null ? body.retroEnabled() : current.retroEnabled();
        boolean stats = body.statsEnabled() != null ? body.statsEnabled() : current.statsEnabled();
        String day = current.inspectionDay();
        if (body.inspectionDay() != null) {
            InspectionDays.validate(body.inspectionDay());
            day = body.inspectionDay().trim().toUpperCase();
        }

        repository.update(retro, stats, day);
    }
}
