# IDEA 运行实验一

1. 打开本项目的根目录并导入根目录的 `pom.xml`。在 **File → Project Structure → Project SDK** 选择 JDK 17。本机 JDK 目录为 `/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`。
2. 打开 **Run → Edit Configurations → Tomcat Server → Local**，将 **Application server** 指向 Apache Tomcat 10.1.62。本机已配置的目录为 `项目根目录/.lab-local/apache-tomcat-10.1.62`。将 **JRE** 选为 17，**HTTP port** 填 8081，**URL** 填 `http://localhost:8081/course-system/`。
3. 在 **Deployment** 中保留一个 artifact `course-system:war exploded`，将 **Application context** 填为 `/course-system`。也可以部署 Maven 生成的 `target/course-system.war`。
4. 本机专用 Tomcat 的 `bin/setenv.sh` 会读取项目根目录的 `.env`。其他电脑按[数据库说明](../db/README.md)初始化 PostgreSQL，并在 Tomcat 运行环境的 **Startup/Connection** 设置三个 `COURSE_DB_*` 变量。
5. 点击 **▶ Run**，等控制台显示部署成功后，访问[选课系统](http://localhost:8081/course-system/)。用 `20260001 / demo123` 登录可看到 CS001、CS002、CS004 三门可选课程。

本机实验库监听 55432。电脑重启后若数据库未启动，可在项目根目录执行以下命令。

```sh
/opt/homebrew/opt/postgresql@16/bin/pg_ctl -D "$PWD/.lab-local/pgdata" \
  -l "$PWD/.lab-local/postgres.log" -o "-p 55432 -h 127.0.0.1 -k $PWD/.lab-local/socket" -w start
```
