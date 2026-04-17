package com.loree;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * SpringDoc OpenAPI 全局配置。
 *
 * <p>产出规格：
 * <ul>
 *   <li>Swagger UI：{@code http://localhost:8080/swagger-ui.html}</li>
 *   <li>OpenAPI JSON：{@code http://localhost:8080/v3/api-docs}</li>
 *   <li>全局安全方案：{@code X-Current-Role} Header —— Swagger UI 右上 Authorize 可一次性填入，
 *       后续所有接口调用自动带上。</li>
 * </ul>
 *
 * <p>此处放在 {@code app} 模块（而非 {@code infrastructure-common}）是为了避免底层基础设施模块
 * 反向依赖仅 app 需要的 {@code springdoc-openapi-starter}。
 */
@Configuration
public class OpenApiConfig {

    private static final String ROLE_HEADER_SCHEME = "RoleHeader";

    @Bean
    public OpenAPI loreeOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Loree API")
                        .version("0.1.0-SNAPSHOT")
                        .description("""
                                知鹿 Loree —— 个人学习执行力与知识沉淀系统

                                所有写操作接口都需要在请求头携带 `X-Current-Role: MIND` 或 `X-Current-Role: BODY`。
                                点击右上角 "Authorize" 按钮一次性填入即可，后续所有调用自动带上。
                                """))
                .addSecurityItem(new SecurityRequirement().addList(ROLE_HEADER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(ROLE_HEADER_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-Current-Role")
                                .description("当前角色：MIND（精神）或 BODY（身体）")));
    }
}
