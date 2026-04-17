plugins {
    `java-library`
}

description = "Loree Shared Kernel — 聚合根基类、领域事件接口、CQRS 接口、角色枚举等，零框架依赖"

dependencies {
    // 只引入纯注解/接口的 modulith-api 用于声明模块边界（package-info @ApplicationModule）
    // compileOnly：不进入 shared-kernel 发布产物，运行时由 app 侧 starter 传入
    compileOnly(libs.spring.modulith.api)

    testImplementation(libs.spring.boot.starter.test)
}
