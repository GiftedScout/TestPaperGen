# 功能截图与联调记录（PR #5）

来源：[PR #5](https://github.com/GiftedScout/TestPaperGen/pull/5) · [归档快照 cb6b4f1](https://github.com/irs-ning/TestPaperGen/tree/cb6b4f18ca5b746cd2d545a7f3318bea75db0b84) · [任务 A 原记录](https://github.com/irs-ning/TestPaperGen/blob/cb6b4f18ca5b746cd2d545a7f3318bea75db0b84/docs/12-任务包A-验收记录.md) · [任务 B 原记录](https://github.com/irs-ning/TestPaperGen/blob/cb6b4f18ca5b746cd2d545a7f3318bea75db0b84/docs/13-任务包B-验收记录.md)

以下为贡献者在另一套任务 B 实现上的记录，不代表当前主分支的测试结果或界面基准。截图按原文件归档。

## 验证范围与限制

- 原环境报告：后端 63 项测试通过，前端构建通过。AI 配置测试依赖 `AiConfigService` 和 `AiConfigStore`，主分支使用 `AiSettingsManager` 等不同实现，未移植这些测试。
- MariaDB 10.11.20 联调覆盖登录、题库、组卷、考试、判分和学习报告。未实测 MySQL 8、双机通知或 375px 移动端；AI 批量解析截图使用 Mock，不验证真实模型。
- 学生端通过直接写入发布记录、指派试卷并设置 36 道题的答案确认状态准备数据，未覆盖完整教师发布流程。确认前为 0 分、33 题不计分；确认后为 58/84 分、3 题待评。
- 配置重启验证：保存 `temperature=0.7` 和 `maxTokens=1500` 后，使用相同配置目录重启，两个值均从磁盘读回；全部重置后文件不再存在。
- 历史缺陷：约 100 字符的试卷 UID 超出 `exam_publish.test_paper_uid` 的 `varchar(64)` 限制，报错 1406，联调环境临时扩至 255。归档时[主分支迁移脚本](../../database/migrations/002_task_a_exam.sql)已使用 `varchar(255)`；已有数据库是否执行迁移需另查。

## 截图索引

| 序号 | 页面 |
| --- | --- |
| 1 | [登录页](screenshots/01-login.jpg) |
| 2 | [注册弹窗](screenshots/02-register-modal.jpg) |
| 3 | [首页工作台](screenshots/03-home-dashboard.jpg) |
| 4 | [题库](screenshots/04-questionbank.jpg) |
| 5 | [组卷](screenshots/05-generator.jpg) |
| 6 | [AI 配置·全部参数](screenshots/06-ai-config-all.jpg) |
| 7 | [AI 配置·提示词](screenshots/07-ai-config-prompt.jpg) |
| 8 | [AI 配置·连接验证](screenshots/08-ai-config-test.jpg) |
| 9 | [AI 配置·变更历史](screenshots/09-ai-config-history.jpg) |
| 10 | [出题历史](screenshots/10-question-gen-history.jpg) |
| 11 | [考试管理](screenshots/11-exam-manage.jpg) |
| 12 | [答案治理](screenshots/12-answer-audit.jpg) |
| 13 | [管理员后台](screenshots/13-admin-users.jpg) |
| 14 | [学生端·我的考试](screenshots/14-exam-list.jpg) |
| 15 | [学生端·在线作答](screenshots/15-exam-answer.jpg) |
| 16 | [学生端·作答结果](screenshots/16-exam-result.jpg) |
| 17 | [学生端·学习报告](screenshots/17-exam-report.jpg) |
| 18 | [题目编辑](screenshots/18-question-edit.jpg) |
| 19 | [题库概览弹窗](screenshots/19-question-overview.jpg) |
| 20 | [AI 单题解析弹窗](screenshots/20-ai-analysis-modal.jpg) |
| 21 | [AI 批量解析结果](screenshots/21-ai-batch-result.jpg) |
| 22 | [出题历史报告抽屉](screenshots/22-history-report.jpg) |
