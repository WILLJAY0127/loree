plugins {
    `java-library`
}

description = "Loree M1 任务管理限界上下文（TaskManagement BC）"

dependencies {
    api(project(":shared-kernel"))
    implementation(project(":infrastructure-common"))

    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.modulith.starter.core)

    // OpenAPI / Swagger 注解（用于 REST 适配器层的 @Operation / @Tag）
    compileOnly(libs.springdoc.openapi.starter)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.modulith.starter.test)
    testImplementation(libs.archunit.junit5)
}
