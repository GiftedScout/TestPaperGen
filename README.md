# TestPaperGen

在线组卷系统：题库管理、算法自动组卷、Word 试卷导出，以及基于大模型的试题解析自动生成。

前后端分离 Web 应用，后端 Java Spring Boot，前端 React + Umi，MySQL 存储，遗传算法与贪心算法完成自动组卷。

## 功能特性

**题库与组卷**
- 账号注册与登录，基于拦截器的登录鉴权，未登录无法访问业务接口
- 题库管理：选择题、判断题、填空题、阅读题、设计题；增删改查；Excel 批量导入
- 手动组卷：从题库勾选题目直接成卷
- 自动组卷：按章节、难度、题型数量、总分等条件，遗传算法 + 贪心算法自动选题，支持一次生成多套 A/B 平行卷
- 试卷导出：OpenXML 格式 Word 试卷与参考答案；新组卷和历史重导出可选「附带解析」，默认保持原输出
- 出卷历史：保存出卷记录，支持历史试卷查看与二次编辑
- 数据可视化：基于 ECharts 的题库与试卷题型、难度分布统计

**AI 试题解析**
- 一键生成：选中题目生成解析并自动入库，解析状态可在题库页筛选
- 批量生成：题库页多选后批量生成，结果弹窗逐题展示成功/失败与原因
- 解析查看与人工编辑：生成后可手工修改并保存
- 管理员配置页：顶部导航「AI 配置」（`/aiConfig`），可改接口地址、模型、Key，支持**拉取模型列表**与**连通性测试**，保存即时生效
- 密钥边界：只写后端进程内存、脱敏回显（`sk-****1234`）、不入库、不写浏览器存储；重启后回落到配置文件
- 容错设计：空返回/限流/5xx 自动重试 3 次，401/403/404 直接给中文提示；失败原因展示在弹窗内，不影响组卷等主流程
- Mock 模式：未配置密钥时生成 `[Mock]` 占位解析，开发联调不消耗额度

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 8 · Spring Boot 2.2.5 · MyBatis · MySQL |
| 前端 | React 16 · Umi 3 · Ant Design 4 · ECharts 5 |
| 算法 | 遗传算法 + 贪心算法 |
| AI 调用 | 第三方大模型 API（OpenAI 兼容协议），RestTemplate，15s 超时 |
| 文档导出 | Apache POI（OpenXML Word） |

## 快速开始

前置依赖：**JDK 8**、**Maven 3.6+**、**Node.js 14+（建议 16）**、**MySQL 5.7+/8.0**（字符集 utf8mb4）。下面的命令与操作系统无关，按你本机实际的软件安装位置执行即可。

```bash
# 1. 建库并导入（先建库，再按编号顺序执行脚本）
mysql -u root -p -e "create database if not exists test_paper_generation default charset utf8mb4"
mysql -u root -p test_paper_generation < database/base/test_paper_generation_base.sql
mysql -u root -p test_paper_generation < database/migrations/001_ai_analysis.sql
mysql -u root -p test_paper_generation < database/migrations/002_task_a_exam.sql

# 2. 后端（默认 8080，可用 SERVER_PORT 覆盖）
cd TestPapaerGen-Backend
mvn -DskipTests package
DB_PASSWORD=你的密码 AI_API_KEY=sk-xxx java -jar target/test-paper-generation-3.0.0.jar

# 3. 前端开发服务器（另开终端，8000；接口由 dev server 代理到 8080）
cd TestPapaerGen-Frontend
npm install
npm start
```

开发态打开 <http://localhost:8000>。生产/局域网部署走同源方式：

```bash
# 构建前端产物
cd TestPapaerGen-Frontend
npm run build

# 方式 A：产物放到运行目录，后端按 WEB_DIST_DIR 托管（默认 ./frontend-dist）
# 方式 B：把 dist 内容拷进 TestPapaerGen-Backend/src/main/resources/static/ 后重新打包
```

同源部署后只暴露后端一个端口，页面与接口同源、无跨域；局域网其他机器用 `http://本机IP:8080` 访问即可。数据库密码、端口、AI 密钥全部通过环境变量或命令行参数注入，见下方「配置」；不要把任何密钥写进 `application.yml` 后提交。

### 关于启动脚本

本仓库**不收录环境专用的启动脚本**。原因很直接：JDK / Maven / MySQL 的安装位置、端口占用、代理设置、Node 版本每台机器都不一样，把 `D:\...` 这类绝对路径写进脚本提交上去，对别人只是一堆失效命令，还会掩盖"到底需要哪些前置条件"。

需要一键启动时，请按自己的环境写一个，放在本地并加入 `.gitignore`，不要提交；要交接给他人时，写清**前置条件 + 命令**，而不是附一个只在你机器上成立的脚本。

> 端口约定已统一：后端 `SERVER_PORT`（默认 8080），前端开发服务器 8000 只做代理，不再做端口字符串替换。生产同源部署时前后端共用 `SERVER_PORT` 一个入口。

## 配置

### 环境变量

| 变量 | 必填 | 说明 |
|---|---|---|
| `SERVER_PORT` | 否 | 后端监听端口，默认 `8080`；同源部署时前端与接口共用此端口 |
| `DB_URL` | 否 | JDBC 连接串，默认 `jdbc:mysql://127.0.0.1:3306/test_paper_generation?...` |
| `DB_USERNAME` | 否 | 数据库用户名，默认 `root` |
| `DB_PASSWORD` | 是 | 数据库密码 |
| `WEB_DIST_DIR` | 否 | 前端构建产物目录，默认 `./frontend-dist`；也可放进 `classpath:/static/` |
| `CORS_ALLOWED_ORIGINS` | 否 | 仅跨来源部署时需要，逗号分隔；同源部署留空即不放开跨域 |
| `AI_API_KEY` | 否 | 大模型 API Key；不配置则 AI 模块运行在 Mock 模式 |
| `AI_CONFIG_DIR` | 否 | AI 配置持久化目录，默认 `~/.testpapergen`（不在 git 工作区内） |
| `AI_CONFIG_SECRET` | 否 | 配置文件加密密钥（Base64 的 16/24/32 字节）；不配置则自动生成 `secret.key` |
| `AI_ENABLED` 等 | 否 | 其余 `ai.*` 参数均可用 `AI_BASE_URL`、`AI_MODEL`、`AI_TIMEOUT_MS` 等环境变量覆盖 |

### AI 模块（`application.yml` → `ai.*`）

| 配置 | 默认 | 说明 |
|---|---|---|
| `ai.enabled` | `false` | 总开关；`false` 时返回 `[Mock]` 占位解析 |
| `ai.provider` | `openai-compatible` | 提供商标识 |
| `ai.base-url` | `https://api.openai.com/v1` | OpenAI 兼容接口地址，需含 `/v1` |
| `ai.model` | `gpt-3.5-turbo` | 模型名，建议 `deepseek-chat` |
| `ai.api-key` | 空 | 建议通过 `AI_API_KEY` 注入，或由管理员在页面填写后加密落盘 |
| `ai.timeout-ms` | `15000` | 连接/读取超时 |
| `ai.max-tokens` | `1200` | 单次生成上限；提示词要求 200 字内，留余量防截断 |
| `ai.temperature` | `0.3` | 采样温度，低温更稳定 |
| `ai.max-analysis-length` | `2000` | 解析长度上限（字符），超出不落库 |
| `ai.prompt-template` | 见 yml | 提示词模板，占位符 `{topicType}` `{topic}` `{answer}` |

### 运行时配置与持久化

管理员在 `/aiConfig` 可以看到并修改调用链上的**全部**参数：启用开关、接口地址、模型、密钥、超时、token 上限、采样温度、解析长度上限、提示词全文。保存后立即生效并加密写入配置文件，重启保持。

- **来源优先级**：本次运行内修改 > 磁盘持久化 > 环境变量 > `application.yml`。页面每个参数都标注当前来源，启动日志也会打印生效来源摘要。
- **加密落盘**：整份配置用 AES/GCM 加密，密钥来自 `AI_CONFIG_SECRET` 或同目录自动生成的 `secret.key`；界面、日志、变更历史均不出现明文 Key。
- **恢复默认**：支持单项与整页恢复，恢复后重启仍为默认值。
- **变更历史**：记录时间、操作者、改动项与旧值→新值，密钥只记「已更换」，最多保留 100 条。
- **提示词预览**：用真实题目渲染最终发送文本，渲染逻辑与正式调用共用同一份代码。
- **故障降级**：配置文件损坏时自动另存为 `*.corrupt-时间戳`，服务以默认配置启动并给出可读提示；磁盘不可写时明确报错并回滚内存值。

完整配置与提示词调优说明见 [docs/03-AI解析模块.md](docs/03-AI解析模块.md)。

## 已知限制

| 事项 | 说明 |
|---|---|
| 题库答案大量为占位符 | 当前开发库 589 题中 587 题 `answer` 是 `AAAA`，**自动判题需先做答案治理**，见 [docs/10](docs/10-任务包A-学生端与判题报告.md) A0 |
| 历史重导出无解析快照 | 重导出读取当前题库内容与解析，题库更新会反映到历史试卷 |
| 批量生成为顺序执行 | 耗时 ≈ 题数 × 单次耗时，建议单批 ≤ 10 题 |
| 答案反推参数固定 | 答案反推使用内部固定的 `temperature=0`、`max_tokens=200`，不走页面可调参数 |
| 前端单测无法运行 | `@umijs/test` 的既有 Babel 版本冲突未在包 B 内升级，前端以 `npm run build` 作为交付验证 |

## 文档

| 文档 | 内容 |
|---|---|
| [docs/01-需求摘要.md](docs/01-需求摘要.md) | 产品需求：功能规格与非功能规格 |
| [docs/02-框架设计.md](docs/02-框架设计.md) | 系统组成、模块边界与修改约束、数据模型 |
| [docs/03-AI解析模块.md](docs/03-AI解析模块.md) | AI 模块设计：配置、流程、容错、Mock、扩展 |
| [docs/04-数据库变更.md](docs/04-数据库变更.md) | 数据库变更与回滚 |
| [docs/05-接口文档.md](docs/05-接口文档.md) | 接口清单与约定 |
| [docs/06-开发任务清单.md](docs/06-开发任务清单.md) | 路线图、验收标准、已知限制 |
| [docs/07-交接说明.md](docs/07-交接说明.md) | 开发环境搭建、目录速查、故障排查 |
| [docs/08-M3导出与集成.md](docs/08-M3导出与集成.md) | M3 变更范围、参数语义与验证记录 |
| [docs/09-人工验收手册.md](docs/09-人工验收手册.md) | A–H 八组人工验收步骤与踩坑提示 |
| [docs/10-任务包A-学生端与判题报告.md](docs/10-任务包A-学生端与判题报告.md) | 任务包 A：学生端、自动判题、综合报告、局域网消息 |
| [docs/11-任务包B-平台化与体验优化.md](docs/11-任务包B-平台化与体验优化.md) | 任务包 B：UI 现代化、AI 参数全量暴露、配置持久化、跨平台运行 |
| [docs/12-任务包A-验收记录.md](docs/12-任务包A-验收记录.md) | 任务包 A 验收记录：学生端、自动判题与综合报告 |
| [docs/13-任务包B-验收记录.md](docs/13-任务包B-验收记录.md) | 任务包 B 验收记录：界面、参数治理、持久化与跨平台 |

## 开发规范

- 分支：`main` 保持可编译、可启动；功能开发走 `feature/*` 分支，通过 PR 合并
- Commit：`<模块>: <做了什么>`，如 `ai: 新增批量生成接口`
- 数据库变更：必须新增 `database/migrations/` 编号脚本，幂等且附回滚说明，不允许直接修改 base 脚本
- 禁止提交：数据库密码、AI 密钥、本地配置文件（根 `.gitignore` 已屏蔽）
- 测试：后端改动需保证 `mvn test` 全绿（当前 63 项）；前端改动需 `npm run build` 通过

## 许可证

本项目采用 [Apache License 2.0](LICENSE) 授权。项目包含上游基线代码，相关权利归属与第三方组件许可见 [NOTICE](NOTICE)。

## 致谢

- 基线代码来源：[TestPapaerGen-WebApp](https://github.com/yx8118/TestPapaerGen-WebApp)，作者 inferno0303。
