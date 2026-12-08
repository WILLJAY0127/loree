package com.loree.mvp;

import com.loree.mvp.config.LoreeProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * 知鹿 Loree MVP 启动入口。
 *
 * <p>独立于旧业务模块：只扫描 {@code com.loree.mvp}，使用自己的 Flyway 迁移与
 * PostgreSQL schema（{@code loree_mvp}），不读写旧表。
 */
@SpringBootApplication
@EnableConfigurationProperties(LoreeProperties.class)
public class MvpApplication {

    public static void main(String[] args) {
        SpringApplication.run(MvpApplication.class, args);
    }
}
