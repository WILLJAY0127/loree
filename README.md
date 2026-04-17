# 知鹿 Loree

> 个人学习执行力与知识沉淀系统 — 后端仓库

一个基于 **DDD + CQRS + Event Sourcing + 六边形架构** 的单用户学习管理系统。
详细产品与架构文档见 `../需求文档/终版/`。

---

## 技术栈

| 层次 | 选型 |
|------|------|
| 语言 | Java 21 (LTS) |
| 框架 | Spring Boot 3.3 |
| 模块化 | Spring Modulith 1.2 |
| 数据库 | PostgreSQL 16 |
| 事件存储 | 手动实现（`PostgresEventStore` + JSONB） |
| 数据访问 | Spring JDBC（写）/ JDBC Template（读） |
| 数据库迁移 | Flyway 10 |
| API 文档 | SpringDoc OpenAPI 2.x（Swagger UI） |
| 构建工具 | Gradle 8 (Kotlin DSL) + 版本目录 |
| 测试 | JUnit 5 + ArchUnit |

---

## 模块结构

```
loree/
├── app/                       # Spring Boot 启动入口
├── shared-kernel/             # 共享内核（聚合根基类、事件接口、角色枚举等）
├── infrastructure-common/     # 公共基础设施（PostgresEventStore、AOP、Filter）
├── task-management/           # M1 任务管理（限界上下文）
├── knowledge-network/         # M2 知识网络（限界上下文）
└── review-scheduling/         # M3 复习调度（限界上下文）
```

模块间通过 **Spring Modulith 事件发布** 通信，严禁跨模块直接调用。

---

## 本地开发环境

### 前置要求

- **JDK 21**（必须，使用了 `sealed` / `record` / `pattern matching`）
  - 推荐 [Eclipse Temurin 21](https://adoptium.net/temurin/releases/?version=21)
  - 安装时勾选 `Set JAVA_HOME` 和 `Add to PATH`
- **PostgreSQL 16**（M1.2 里程碑后才需要）
  - Windows: [官方安装包](https://www.postgresql.org/download/windows/)
  - 或 Docker: `docker compose -f docker-compose.dev.yml up -d`（M1.2 补）

### 启动

```powershell
# Windows PowerShell
.\gradlew.bat :app:bootRun

# 默认使用 dev profile，端口 8080
```

启动后访问：

| 端点 | 说明 |
|------|------|
| http://localhost:8080/actuator/health | 健康检查 |
| http://localhost:8080/swagger-ui.html | API 文档（M1.3 后） |

---

## 构建与测试

```powershell
# 编译所有模块
.\gradlew.bat build

# 运行所有测试（含 ArchUnit 分层校验）
.\gradlew.bat test

# 构建可部署 fat jar
.\gradlew.bat :app:bootJar
```

---

## 开发路线图

见 `../需求文档/终版/项目文档总览与开发路线图.md`。

当前进度：**Phase 1 / M1.1 进行中**
