plugins {
    java
    alias(libs.plugins.spring.boot)
}

description = "知鹿 Loree MVP（CRUD 单体，独立于旧业务模块）"

dependencies {
    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.actuator)

    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    runtimeOnly(libs.postgresql.driver)

    testImplementation(libs.spring.boot.starter.test)
}
