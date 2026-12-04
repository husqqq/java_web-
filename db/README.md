# 实验数据库

已验证 PostgreSQL 16.15、UTF-8 数据库和 JDBC 驱动 `org.postgresql:postgresql:42.7.11`。数据库运行在独立进程中。下面的命令在项目根目录执行，示例端口为 5432。数据库管理员仅用于初始化，Tomcat 使用只读账号 `course_app`。

## 1. 启动 PostgreSQL 16

macOS 使用 Homebrew 可执行以下命令。其他系统可使用 PostgreSQL 16 安装程序或系统包，启动服务后使用相同的 SQL。

```sh
brew install postgresql@16
brew services start postgresql@16
export PATH="$(brew --prefix postgresql@16)/bin:$PATH"
pg_isready -h 127.0.0.1 -p 5432
```

## 2. 建库并导入

以本机数据库管理员身份执行。示例中的工具使用当前系统用户名连接本地数据库。如管理员为其他用户，请在这些命令中加上 `-U 管理员名`。创建角色时交互设置单独的数据库密码。

```sh
createuser --pwprompt course_app
createdb --template=template0 --encoding=UTF8 course_system
psql -X -v ON_ERROR_STOP=1 -d course_system -f db/init.sql
psql -X -v ON_ERROR_STOP=1 -d course_system \
  -c 'GRANT USAGE ON SCHEMA course_lab TO course_app' \
  -c 'GRANT SELECT ON course_lab.students, course_lab.courses TO course_app'
```

角色和数据库只创建一次。在专用实验库中重复执行 `db/init.sql` 会恢复两名学生和四门课程的统一数据。脚本在一个事务内更新这六条记录，保留其他记录。验收应使用从空库初始化的专用数据库。

## 3. 测试连接并配置 Tomcat

```sh
psql -h 127.0.0.1 -p 5432 -U course_app -W -d course_system \
  -c 'SELECT course_id, remaining FROM course_lab.courses ORDER BY course_id'
export COURSE_DB_URL='jdbc:postgresql://127.0.0.1:5432/course_system'
export COURSE_DB_USER='course_app'
export COURSE_DB_PASSWORD='替换为创建角色时设置的密码'
```

查询应显示 CS001、CS002、CS003、CS004，剩余名额依次为 15、8、0、20。在导出变量的同一终端启动 Tomcat。使用 IDEA 时，在 Tomcat 运行配置的 Environment variables 中填写这三个变量，并在 Deployment 中设置上下文为 `/course-system`。修改变量后重启 Tomcat。真实连接配置仅保存在本机。
