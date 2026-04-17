-- 知鹿 Loree 数据库初始化脚本
-- 用法：psql -U postgres -f scripts/init-databases.sql
--
-- 此脚本会：
--   1. 创建项目专用用户 loree_dev（密码同名，仅用于本地开发）
--   2. 创建两个数据库：loree（开发）、loree_test（集成测试）
--   3. 授予必要权限（兼容 PG 15+ 对 public schema 权限的收紧）
--
-- 如需在生产或团队环境使用，请修改用户密码为强密码。
--
-- 注意：本脚本为 UTF-8 编码。Windows 上运行需先启用系统 UTF-8（代码页 65001），
-- 否则 psql 默认 GBK 客户端编码会解析失败。

-- 创建用户（若已存在则跳过）
DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'loree_dev') THEN
        CREATE USER loree_dev WITH PASSWORD 'loree_dev' CREATEDB;
        RAISE NOTICE '用户 loree_dev 创建成功';
    ELSE
        RAISE NOTICE '用户 loree_dev 已存在，跳过';
    END IF;
END
$$;

-- 创建 loree 数据库（若已存在则跳过）
SELECT 'CREATE DATABASE loree OWNER loree_dev ENCODING ''UTF8'''
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'loree')
\gexec

-- 创建 loree_test 数据库（若已存在则跳过）
SELECT 'CREATE DATABASE loree_test OWNER loree_dev ENCODING ''UTF8'''
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'loree_test')
\gexec

-- 授予数据库级别权限
GRANT ALL PRIVILEGES ON DATABASE loree      TO loree_dev;
GRANT ALL PRIVILEGES ON DATABASE loree_test TO loree_dev;

-- 切到 loree 库授 schema 权限（PG 15+ 必须）
\connect loree
GRANT ALL ON SCHEMA public TO loree_dev;

-- 切到 loree_test 库授 schema 权限
\connect loree_test
GRANT ALL ON SCHEMA public TO loree_dev;

-- 验证
\connect postgres
\l loree
\l loree_test

\echo '=== 初始化完成 ==='
\echo '开发库: loree       用户: loree_dev  密码: loree_dev'
\echo '测试库: loree_test  用户: loree_dev  密码: loree_dev'
\echo '记得在团队/生产环境修改密码！'
