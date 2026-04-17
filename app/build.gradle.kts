plugins {
    java
    alias(libs.plugins.spring.boot)
}

description = "Loree 启动模块 —— 聚合所有限界上下文，运行时组装"

dependencies {
    // 核心 Spring Boot
    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.validation)

    // Swagger UI（M1.3 启用后生效）
    implementation(libs.springdoc.openapi.starter)

    // 限界上下文模块
    implementation(project(":shared-kernel"))
    implementation(project(":infrastructure-common"))
    implementation(project(":task-management"))
    implementation(project(":knowledge-network"))
    implementation(project(":review-scheduling"))

    // Spring Modulith（运行时模块治理 + JDBC 事件发布注册表）
    implementation(libs.spring.modulith.starter.core)
    implementation(libs.spring.modulith.starter.jdbc)

    // 测试
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.modulith.starter.test)
    testImplementation(libs.archunit.junit5)
}
