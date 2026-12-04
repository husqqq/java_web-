# 数据库配置

使用独立运行的 PostgreSQL 16（本机实验实例为 16.15），编码 UTF-8。驱动为 `org.postgresql:postgresql:42.7.11`。PostgreSQL 自带的 pgcrypto 扩展用于兼容原系统的 BCrypt 账号，应用端仅使用 JDBC 驱动。

1. 安装并启动 PostgreSQL 16。macOS 可执行 `brew install postgresql@16` 和 `brew services start postgresql@16`。以下命令从项目根目录，以本机数据库管理员身份运行。
2. 创建应用角色和专用库，首次设置的数据库密码与应用登录密码分开。

```sh
createuser --pwprompt course_app
createdb --template=template0 --encoding=UTF8 course_system
psql -X -v ON_ERROR_STOP=1 -d course_system -f db/init.sql
psql -X -v ON_ERROR_STOP=1 -d course_system -f scripts/seed-demo-accounts.sql
psql -X -v ON_ERROR_STOP=1 -d course_system \
  -c 'GRANT USAGE ON SCHEMA xuanke_servlet TO course_app' \
  -c 'GRANT SELECT,INSERT,UPDATE,DELETE ON ALL TABLES IN SCHEMA xuanke_servlet TO course_app' \
  -c 'GRANT USAGE,SELECT ON ALL SEQUENCES IN SCHEMA xuanke_servlet TO course_app'
```

初始化在一个事务内建立业务表并插入指定的两个学生和四门课程。重复执行跳过已有主键。应用通过同一套表读取课程、验证账号、选退课和排候补。初始占用数保存于 courses.reserved，实时余位等于容量减去初始占用数和已确认的选课人数。额外演示账号脚本提供 student、teacher 和 admin 等账号。标准验收只需上述四门课。

3. 测试连接，向启动 Tomcat 的终端或 IDEA 运行配置传入连接信息，然后启动或重启服务。

```sh
psql -h 127.0.0.1 -p 5432 -U course_app -W -d course_system \
  -c 'SELECT id,name,capacity FROM xuanke_servlet.courses ORDER BY id'
export COURSE_DB_URL='jdbc:postgresql://127.0.0.1:5432/course_system'
export COURSE_DB_USER='course_app'
export COURSE_DB_PASSWORD='替换为专用角色密码'
```

本机验收连接已写入 Git 忽略的 .env 文件，指向 55432/course_system。原业务数据库 5433/xuanke 已做兼容迁移，保留原账号、课程和选课历史。要使用历史数据，可将同一应用的三个连接变量改为原库对应值，重启后显示该库实际的课程与余位。
