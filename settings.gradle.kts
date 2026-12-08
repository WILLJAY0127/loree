rootProject.name = "loree"

// 版本目录由 Gradle 8+ 自动从 gradle/libs.versions.toml 生成，无需显式 create("libs")
dependencyResolutionManagement {
    repositories {
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        maven { url = uri("https://maven.aliyun.com/repository/spring") }
        mavenCentral()
    }
}

pluginManagement {
    repositories {
        maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        gradlePluginPortal()
    }
}

include(
    "mvp",
    "app",
    "shared-kernel",
    "infrastructure-common",
    "task-management",
    "knowledge-network",
    "review-scheduling",
)
