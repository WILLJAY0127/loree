package com.loree.platform;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * PUT /api/v1/settings 请求体 —— 字段均可缺省，缺省表示不修改该项。
 */
@JsonInclude(JsonInclude.Include.NON_ABSENT)
public record UpdateUserSettingsRequest(
        Boolean retroEnabled,
        Boolean statsEnabled,
        String inspectionDay
) {
}
