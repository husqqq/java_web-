# java_web实验 · 高校选课系统

本项目在原完整选课系统上实现实验一 v1.1 契约。根目录构建一个 `course-system.war`，入口为 `/course-system/`。[IDEA 配置与本机入口](docs/IDEA-Tomcat.md)。

验证码、访客待选与合并、课程搜索、选退课、FIFO 候补递补、课表、教师课程与名单、管理员维护都在同一个应用中。学生使用同一个工作台切换“可选课程”“课程广场”“我的选课”和“我的课表”。公开登录接口接受标准表单；网页另外提交猫狗验证码，访客通过单独的“访客进入”按钮建立访客会话。

## 构建与运行

验收环境为 JDK 17、Maven 3.9.11、Tomcat 10.1.62、Jakarta Servlet 6.0 和 PostgreSQL 16.15。Python 3 用于制作源码包和运行接口检查。

1. 安装 JDK 17 和 Maven 3.9.x，配置 `JAVA_HOME` 和 `PATH`。运行 `java -version` 和 `mvn -v`，确认二者均使用 Java 17。
2. 下载并解压 [Apache Tomcat 10.1.62](https://archive.apache.org/dist/tomcat/tomcat-10/v10.1.62/bin/)，将 `CATALINA_HOME` 设为其安装目录。
3. 按[数据库说明](db/README.md)启动 PostgreSQL、导入 `db/init.sql`，设置 `COURSE_DB_URL`、`COURSE_DB_USER`、`COURSE_DB_PASSWORD`。
4. 在同一终端、项目根目录执行 `./scripts/run.sh`。脚本构建 WAR 和源码包，在临时 Tomcat 实例中部署，并以前台方式运行。按 Ctrl+C 停止。默认 HTTP 端口为 8080。
5. 打开 [学生登录页](http://localhost:8080/course-system/index.html)，用下表的虚构账号登录。

| 学号 | 密码 | 学生姓名 |
| --- | --- | --- |
| 20260001 | demo123 | 张三 |
| 20260002 | demo456 | 李四 |
| teacher | 123456 | 演示教师（发布课程、管理本人课程及名单） |
| admin | 123456 | 演示管理员（教务及账号管理） |

**手工部署**也可以直接在根目录执行 `mvn clean package`。在 Tomcat 已停止时，把 `target/course-system.war` 放入实例的 `webapps/`。如果曾部署旧版，先移走旧的 `webapps/course-system/` 展开目录，再启动 Tomcat。IDEA 可直接将根目录的 `pom.xml` 作为 Maven 项目打开。

## 四层职责

| 层 | 源码目录 | 职责 |
| --- | --- | --- |
| View | `src/main/webapp/` | 提交表单，使用相对路径发起 Fetch 请求，显示课程、空状态和错误 |
| Controller | `src/main/java/edu/course/controller/` | 解析参数，管理容器会话，把 Service 的结果写成 UTF-8 JSON |
| Service | `src/main/java/edu/course/service/` | 精确比较密码，返回仅含学号和姓名的 Student，筛选可选课程，管理角色权限、冲突及候补递补 |
| DAO | `src/main/java/edu/course/dao/` | 用 JDBC 参数化查询 PostgreSQL，映射记录，关闭连接及结果集 |

三个公共 record 位于 `edu.course.model`。DAO 每次查询都读取数据库，包含满员课程。工作台通过同库的业务服务读写选课记录，公开课程接口即时反映选退课产生的余位变化。Servlet 登录成功时更换 Session 并设置 1800 秒不活动超时；登录失败时使原会话失效。浏览器通过 Tomcat 的 `JSESSIONID` Cookie 延续会话。

## HTTP API · v1.1

路径相对于 `/course-system/`。两个接口都返回 `application/json; charset=UTF-8`，设置 `Cache-Control: no-store`，顶层字段为 `code`、`message`、`data`。错误响应的 `data` 为 `null`。

| 请求 | 返回行为 |
| --- | --- |
| `POST api/login` | 以 `application/x-www-form-urlencoded` 发送唯一、非空白的 `studentId` 和 `password`。成功返回 200 / SUCCESS 和学生信息。参数或内容类型无效、URL 含查询串返回 400 / INVALID_PARAMETER。账号或密码错误返回 401 / INVALID_CREDENTIALS。 |
| `GET api/courses` | 已登录返回 200 / SUCCESS 和课程数组，无余位时返回空数组。会话无效返回 401 / UNAUTHORIZED，页面引导重新登录。 |
| 数据库故障 | 两个接口的业务查询均返回 500 / INTERNAL_ERROR。登录过程中发生故障会使已有会话失效。 |

## 验收记录

使用独立 PostgreSQL 实验实例、专用应用账号、Tomcat 10.1.62 和 Chrome 验证。以下各组均通过。

| 编号 | 实测结果 |
| --- | --- |
| T01–T05 | 两个账号分别返回张三和李四。错误密码、不存在的学号返回 401。缺失、空白或重复参数返回 400。 |
| T06–T08 | 无 Cookie 返回 401。登录后只返回 CS001、CS002、CS004，逐字段核对了六列的值、类型与顺序。 |
| T09–T11 | 浏览器刷新保留登录状态，清除 Cookie 后跳转登录并提示。已登录后再次提交错误密码，原会话访问课程返回 401。 |
| T12 | 单独调用 DAO 取得四门课，Service 过滤后为三门，Student 仅有学号和姓名。 |
| T13 | 从源码执行 Maven clean package 完成构建，并用指定的 Tomcat 部署验证。 |
| T14 | 将 CS003 的初始占用数从 40 改为 39，使余位从 0 改为 1，再把初始占用数恢复为 40，同一会话立即看到课程出现和消失。全部课程余位为 0 时，API 返回空数组，浏览器显示“暂无可选课程”。 |
| T15 | 临时禁止连接专用测试数据库后，已认证的课程查询和登录均返回 500。原登录在失败后失效。恢复数据库连接后，登录和查询恢复正常。 |

标准实验库保留四门初始课程。完整选课、候补和角色回归使用独立测试库，脚本见 `scripts/regression/`。指南第 6.1 节将业务限定为数据库查询。标准登录及可选课程查询符合公共契约；保留的验证码、选退课、候补和教务管理涉及数据库写入，超出该只读范围。可在正常启动的实例上执行 `python3 scripts/verify-api.py` 重跑只读接口检查，或传入其他实例的完整上下文地址。浏览器运行截图见[登录页](docs/login.png)和[课程页](docs/courses.png)。

## 四个独立源码包

运行 `python3 scripts/package-layers.py` 可从当前源码重新生成根目录的 [view.zip](view.zip)、[controller.zip](controller.zip)、[service.zip](service.zip) 和 [dao.zip](dao.zip)。脚本逐文件核对压缩内容。四包顶层目录依次为 `webapp/`、`controller/`、`service/` 和 `dao/`。
