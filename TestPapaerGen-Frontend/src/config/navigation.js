// Task A appends entries here and routes in .umirc.ts; the shell remains shared.
export const navigation = [
  { path: '/home', label: '工作台', description: '从题库到试卷，让备课更从容' },
  { path: '/questionBank', label: '题库管理', description: '整理题目、管理解析与知识点' },
  { path: '/questionEdit', label: '题目编辑', description: '维护清晰、可靠的试题内容' },
  { path: '/questionGenerator', label: '试卷编排', description: '手动选题与智能组卷，一处完成' },
  { path: '/questionGenHistory', label: '出卷记录', description: '回顾、调整与重新导出' },
  { path: '/exam', label: '我的考试', description: '查看已发布试卷并按时作答', roles: ['user'] },
  { path: '/examReport', label: '学习报告', description: '按章节与知识点回顾学习表现', roles: ['user'] },
  { path: '/examManage', label: '考试管理', description: '发布试卷、查看提交与班级报告', roles: ['teacher', 'admin'] },
  { path: '/answerAudit', label: '答案治理', description: 'AI 建议与人工确认分离的答案审计', roles: ['teacher', 'admin'] },
  { path: '/admin', label: '账号管理', description: '管理账号与注册申请', roles: ['admin'] },
  { path: '/aiConfig', label: 'AI 配置', description: '理解每个参数，掌握每次变更', roles: ['admin'] },
];
