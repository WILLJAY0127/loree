plugins {
    `java-library`
}

description = "Loree 公共基础设施 —— PostgresEventStore、角色 AOP 切面、Filter、全局异常处理等"

dependencies {
    api(project(":shared-kernel"))

    // Event Store 底层：JdbcTemplate
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.aop)
    implementation(libs.spring.boot.starter.web)

    // Spring Modulith 事件路由 + JDBC 模式事件发布注册表
    implementation(libs.spring.modulith.starter.core)
    implementation(libs.spring.modulith.starter.jdbc)

    // 数据库
    implementation(libs.postgresql.driver)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)

    // Jackson（事件 JSON 序列化）—— Spring Boot 已传递带入，此处显式声明为 api
    api("com.fasterxml.jackson.core:jackson-databind")
    api("com.fasterxml.jackson.datatype:jackson-datatype-jsr310")

    testImplementation(libs.spring.boot.starter.test)
}
