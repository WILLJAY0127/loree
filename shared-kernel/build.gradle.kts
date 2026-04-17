plugins {
    `java-library`
}

description = "Loree Shared Kernel — 聚合根基类、领域事件接口、CQRS 接口、角色枚举等，零框架依赖"

dependencies {
    // 只引入 JSR-305 之类的注解即可；shared-kernel 严禁依赖 Spring
    testImplementation(libs.spring.boot.starter.test)
}
