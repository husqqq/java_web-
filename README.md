# java_web实验 · 高校选课系统（实验一）

学生在 `index.html` 输入学号和密码后进入 `courses.html`。课程页按编号升序展示有余位课程的编号、名称、教师姓名、学分、容量和剩余名额。两个静态页面和两个 Servlet 均部署在同一个 Tomcat 应用中。使用 IntelliJ IDEA 的同学可按[本地部署步骤](docs/IDEA-Tomcat.md)运行。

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

**手工部署**也可以直接在根目录执行 `mvn clean package`。在 Tomcat 已停止时，把 `target/course-system.war` 放入实例的 `webapps/`。如果曾部署旧版，先移走旧的 `webapps/course-system/` 展开目录，再启动 Tomcat。IDEA 可直接将根目录的 `pom.xml` 作为 Maven 项目打开。

## 四层职责

| 层 | 源码目录 | 职责 |
| --- | --- | --- |
| View | `src/main/webapp/` | 提交表单，使用相对路径发起 Fetch 请求，显示课程、空状态和错误 |
| Controller | `src/main/java/edu/course/controller/` | 解析参数，管理容器会话，把 Service 的结果写成 UTF-8 JSON |
| Service | `src/main/java/edu/course/service/` | 精确比较密码，返回仅含学号和姓名的 Student，保留剩余名额大于零的课程 |
| DAO | `src/main/java/edu/course/dao/` | 用 JDBC 参数化查询 PostgreSQL，映射记录，关闭连接及结果集 |

三个公共 record 位于 `edu.course.model`。DAO 每次查询都读取数据库，包含满员课程。Servlet 登录成功时更换 Session 并设置 1800 秒不活动超时；登录失败时使原会话失效。浏览器通过 Tomcat 的 `JSESSIONID` Cookie 延续会话。

### 一次登录中的信息传递

1. **View → Controller**　浏览器把学号和密码编码为表单，通过 `POST ./api/login` 提交。
2. **Controller → Service**　`LoginServlet` 使旧会话失效，检查参数格式和个数，将原始字符串交给 `CourseService.login(studentId, password)`。
3. **Service → DAO**　Service 调用 `CourseDao.findStudentById(studentId)`。DAO 按学号执行参数化查询，将结果映射为 `StudentAccount` 并返回，查无此人时返回 `null`。
4. **结果返回浏览器**　Service 精确比对密码。匹配时返回仅含学号和姓名的 `Student`。Controller 创建 Session、写入 `studentId`，返回 200 和学生 JSON。浏览器进入课程页，在查询时自动携带 Cookie。凭据错误时接口返回 401，登录页显示错误并允许重试。

## HTTP API · v1.1

路径相对于 `/course-system/`。两个接口都返回 `application/json; charset=UTF-8`，设置 `Cache-Control: no-store`，顶层字段为 `code`、`message`、`data`。错误响应的 `data` 为 `null`。

| 请求 | 返回行为 |
| --- | --- |
| `POST api/login` | 以 `application/x-www-form-urlencoded` 发送唯一、非空白的 `studentId` 和 `password`。成功返回 200 / SUCCESS 和学生信息。参数或内容类型无效、URL 含查询串返回 400 / INVALID_PARAMETER。账号或密码错误返回 401 / INVALID_CREDENTIALS。 |
| `GET api/courses` | 已登录返回 200 / SUCCESS 和课程数组，无余位时返回空数组。会话无效返回 401 / UNAUTHORIZED，页面引导重新登录。 |
| 数据库故障 | 两个接口的业务查询均返回 500 / INTERNAL_ERROR。登录过程中发生故障会使已有会话失效。 |

## 验收记录

使用从空库初始化的 PostgreSQL 实验数据库、只读应用账号、Tomcat 10.1.62 和 Chrome 验证。以下各组均通过。

| 编号 | 实测结果 |
| --- | --- |
| T01–T05 | 两个账号分别返回张三和李四。错误密码、不存在的学号返回 401。缺失、空白或重复参数返回 400。 |
| T06–T08 | 无 Cookie 返回 401。登录后只返回 CS001、CS002、CS004，逐字段核对了六列的值、类型与顺序。 |
| T09–T11 | 浏览器刷新保留登录状态，清除 Cookie 后跳转登录并提示。已登录后再次提交错误密码，原会话访问课程返回 401。 |
| T12 | 单独调用 DAO 取得四门课，Service 过滤后为三门，Student 仅有学号和姓名。 |
| T13 | 从源码执行 Maven clean package 构建 WAR，并用指定的 Tomcat 部署验证。 |
| T14 | 将 CS003 的余位从 0 改为 1，再改回 0，同一会话立即看到课程出现和消失。全部课程余位为 0 时，API 返回空数组，浏览器显示“暂无可选课程”。 |
| T15 | 临时禁止连接本次专用测试数据库后，已认证的课程查询和登录均返回 500。原登录在失败后失效。恢复数据库连接后，登录和查询恢复正常。 |

测试结束后已恢复统一数据。当前验收范围内未发现已知功能问题。可在正常启动的实例上执行 `python3 scripts/verify-api.py` 重跑只读接口检查，或传入其他实例的完整上下文地址。浏览器运行截图见[登录页](docs/login.png)和[课程页](docs/courses.png)。

## 四个独立源码包

运行 `python3 scripts/package-layers.py` 可从当前源码重新生成根目录的 [view.zip](view.zip)、[controller.zip](controller.zip)、[service.zip](service.zip) 和 [dao.zip](dao.zip)。脚本逐文件核对压缩内容。`service.zip` 同时包含 `service/` 和 `model/`，解压到 `src/main/java/edu/course/` 即可还原两个 Java 包。其余三个压缩包的顶层目录分别是 `webapp/`、`controller/` 和 `dao/`。
