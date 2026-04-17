plugins {
    `java-library`
}

description = "Loree M2 知识网络限界上下文（KnowledgeNetwork BC）"

dependencies {
    api(project(":shared-kernel"))
    implementation(project(":infrastructure-common"))

    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.modulith.starter.core)
    // TODO [M1.2] 接入 PostgreSQL 后加入：implementation(libs.spring.boot.starter.jdbc)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.modulith.starter.test)
    testImplementation(libs.archunit.junit5)
}
