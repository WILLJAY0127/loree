package com.loree;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.modulith.Modulithic;

/**
 * 知鹿 Loree 应用启动入口。
 *
 * <p>组件扫描基础包 {@code com.loree}，覆盖所有限界上下文模块。
 * 数据源由 Spring Boot 自动配置，连接信息见 {@code application-{profile}.yml}。
 */
@SpringBootApplication(scanBasePackages = "com.loree")
@Modulithic(
        systemName = "Loree",
        sharedModules = {"shared", "infra"}
)
public class LoreeApplication {

    public static void main(String[] args) {
        SpringApplication.run(LoreeApplication.class, args);
    }
}
