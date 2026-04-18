plugins {
    `java-library`
}

description = "Loree M2 知识网络限界上下文（KnowledgeNetwork BC）"

dependencies {
    api(project(":shared-kernel"))
    implementation(project(":infrastructure-common"))

    // 跨 BC 订阅（Conformist）：监听 TaskEvent.Approved 触发沉淀会话开启。
    // 仅单向依赖；反向事件 DepositCompletedEvent 走 shared-kernel.integration 中立契约。
    implementation(project(":task-management"))

    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.modulith.starter.core)

    compileOnly(libs.springdoc.openapi.starter)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.modulith.starter.test)
    testImplementation(libs.archunit.junit5)
}
