# 本地开发环境搭建指南

## 1. PostgreSQL 16 安装（Windows 原生）

### 1.1 下载

访问 [EDB PostgreSQL 官方下载页](https://www.enterprisedb.com/downloads/postgres-postgresql-downloads)，选择：

- **版本**：16.x（最新小版本即可，如 16.4 / 16.6）
- **平台**：Windows x86-64
- 下载 `.exe` 安装包（约 330MB）

### 1.2 安装

双击 `.exe` 运行向导，关键选项：

| 步骤 | 选项 | 建议值 |
|------|------|--------|
| Installation Directory | 安装目录 | `D:\Program Files\PostgreSQL\16`（或默认 `C:\Program Files\PostgreSQL\16`） |
| Select Components | 组件选择 | **全部勾选**（PostgreSQL Server、pgAdmin 4、Stack Builder、Command Line Tools） |
| Data Directory | 数据目录 | 默认 `<Install>\data` 即可 |
| Password | **超级用户 postgres 的密码** | 随便定一个强密码，**务必记住**，例如 `Postgres@Admin2026` |
| Port | 监听端口 | **5432**（默认，不要改） |
| Locale | 区域 | `C`（默认）或 `Chinese_China.936`，个人开发差别不大 |
| Stack Builder | 附加工具 | **取消勾选**（不需要） |

安装完成后验证：

```powershell
# 新开 PowerShell 窗口
psql --version
# 期望输出：psql (PostgreSQL) 16.x
```

> 如果 `psql` 提示「不是内部或外部命令」，说明安装时 PATH 没配好。
> 手动把 `D:\Program Files\PostgreSQL\16\bin` 加到系统 PATH 环境变量。

### 1.3 验证服务已启动

```powershell
Get-Service -Name postgresql*
# 期望看到 Status: Running
```

Windows 安装包会把 PostgreSQL 注册为**自启动服务**，开机自动跑。

---

## 2. 初始化项目数据库

打开新的 PowerShell，执行以下 SQL 脚本创建项目专用用户和两个数据库（一个开发用，一个测试用）：

### 2.1 以超级用户 `postgres` 登录并执行

```powershell
# 启动 psql，输入安装时设的 postgres 密码
psql -U postgres
```

进入 `postgres=#` 交互式提示符后，粘贴以下 SQL：

```sql
-- 创建项目专用用户（注意 PASSWORD 是登录密码，改成你自己的）
CREATE USER loree_dev WITH PASSWORD 'loree_dev' CREATEDB;

-- 创建两个数据库，owner 为 loree_dev
CREATE DATABASE loree      OWNER loree_dev ENCODING 'UTF8';
CREATE DATABASE loree_test OWNER loree_dev ENCODING 'UTF8';

-- 赋予全部权限（PG 16 默认 PUBLIC 权限被收紧，此步骤必做）
GRANT ALL PRIVILEGES ON DATABASE loree      TO loree_dev;
GRANT ALL PRIVILEGES ON DATABASE loree_test TO loree_dev;

-- 验证创建结果
\l
-- 应该能看到 loree 和 loree_test 两行

-- 退出
\q
```

### 2.2 测试连接

```powershell
# 用新用户连上去试试（会提示输密码 loree_dev）
psql -U loree_dev -d loree -h localhost
```

进入 `loree=>` 提示符说明连接成功，输入 `\q` 退出。

### 2.3 赋予 schema 权限（PG 15+ 必须）

PG 15 起默认回收了 `PUBLIC` schema 上的 `CREATE` 权限，所以上面创建用户后还得补一步。重新以 `postgres` 登录：

```powershell
psql -U postgres -d loree
```

```sql
-- 在 loree 数据库里：
GRANT ALL ON SCHEMA public TO loree_dev;
```

```powershell
psql -U postgres -d loree_test
```

```sql
-- 在 loree_test 数据库里：
GRANT ALL ON SCHEMA public TO loree_dev;
```

---

## 3. 一键脚本版本（可选）

如果你愿意省事，把上面的 SQL 存为 `scripts/init-databases.sql`（脚本文件仓库已提供），然后一行命令搞定：

```powershell
psql -U postgres -f scripts/init-databases.sql
```

---

## 4. 验证：启动应用 + Flyway 自动建表

配置完数据库后，回到项目根目录启动：

```powershell
cd d:\myfile\myproject\loree
.\gradlew.bat :app:bootRun
```

启动日志里应看到 Flyway 的输出：

```
Flyway Community Edition ... by Redgate
Database: jdbc:postgresql://localhost:5432/loree (PostgreSQL 16.x)
Successfully validated 3 migrations (execution time ...)
Current version of schema "public": << Empty Schema >>
Migrating schema "public" to version "1 - create event store"
Migrating schema "public" to version "2 - create event publication"
Migrating schema "public" to version "3 - create snapshot store"
Successfully applied 3 migrations to schema "public"
```

通过 pgAdmin 或 psql 连到 `loree` 库查表：

```powershell
psql -U loree_dev -d loree -c "\dt"
```

期望看到：`event_store`、`event_publication`、`snapshot_store`、`flyway_schema_history`。

---

## 5. 常见问题

### 5.1 启动报 `password authentication failed for user "loree_dev"`

你在 `application-dev.yml` 里写的密码和 PG 里创建用户时设的不一致。要么改 yml，要么重设密码：

```sql
ALTER USER loree_dev WITH PASSWORD 'new_password';
```

### 5.2 启动报 `permission denied for schema public`

就是第 2.3 步没做。补上 `GRANT ALL ON SCHEMA public TO loree_dev;` 即可。

### 5.3 启动报 `Connection refused`

PG 服务没跑。`Get-Service postgresql*` 看看状态，没启动就 `Start-Service postgresql-x64-16`。

### 5.4 想把 PG 一键卸了重来

控制面板 → 程序和功能 → PostgreSQL 16 → 卸载。**数据目录（默认 `<Install>\data`）不会自动删**，手动删掉再重装。

---

## 6. 后续：Docker 方式（可选，将来装了 Docker 可用）

项目根目录提供了 `docker-compose.dev.yml`。当你装上 Docker Desktop 后：

```powershell
docker compose -f docker-compose.dev.yml up -d
```

即可一键拉起同样配置的 PG 16 容器，效果等价于原生安装。
