package com.loree.platform;

import java.time.Instant;

/**
 * {@code user_setting} 读模型行（单行 id=1）。
 */
record UserSettingRow(
        boolean retroEnabled,
        boolean statsEnabled,
        String inspectionDay,
        Instant updatedAt
) {
}
