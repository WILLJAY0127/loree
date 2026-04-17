plugins {
    `java-library`
}

description = "Loree 公共基础设施 —— PostgresEventStore、角色 AOP 切面、Filter、全局异常处理等"

dependencies {
    api(project(":shared-kernel"))

    // Event Store 底层：JdbcTemplate —— 暴露给 BC 模块做读模型投影 + app 集成测试
    api(libs.spring.boot.starter.jdbc)
    // Web MVC —— 暴露给 BC 模块写 Controller
    api(libs.spring.boot.starter.web)
    // AOP —— 只在本模块内的 RoleAuthorizationAspect 使用，下游不需要
    implementation(libs.spring.boot.starter.aop)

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
