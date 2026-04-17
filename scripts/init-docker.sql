-- Docker 容器首次启动时自动执行（由 docker-compose 挂载到 /docker-entrypoint-initdb.d/）
-- 主库 loree 已由 POSTGRES_DB 环境变量自动创建，这里只需补上测试库

CREATE DATABASE loree_test OWNER loree_dev ENCODING 'UTF8';
GRANT ALL PRIVILEGES ON DATABASE loree_test TO loree_dev;

\connect loree_test
GRANT ALL ON SCHEMA public TO loree_dev;
