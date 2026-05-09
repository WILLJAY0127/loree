package com.loree.platform;

import com.loree.shared.security.Role;
import com.loree.shared.security.RoleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoleSwitchService {

    private final RoleSwitchAuditRepository auditRepository;

    public RoleSwitchService(RoleSwitchAuditRepository auditRepository) {
        this.auditRepository = auditRepository;
    }

    /**
     * 校验目标角色并写入审计表。实际生效仍依赖客户端下一请求的 {@code X-Current-Role}。
     */
    @Transactional
    public RoleSwitchView switchTo(Role target) {
        String from = RoleContextHolder.currentRole().map(Enum::name).orElse(null);
        auditRepository.insert(from, target.name());
        return new RoleSwitchView(target.name());
    }
}
