import React from 'react';
import { connect, history } from 'umi';
import { Button, Col, Row, Tag } from 'antd';
import {
  ApiOutlined,
  ArrowRightOutlined,
  AuditOutlined,
  BarChartOutlined,
  FileAddOutlined,
  FormOutlined,
  HistoryOutlined,
  OrderedListOutlined,
  ScheduleOutlined,
} from '@ant-design/icons';
import PageShell from '../../components/PageShell';
import DataState from '../../components/DataState';
import { checkCode } from '../../utils/myUtils';
import * as requestService from '../../services/requestServices';
import styles from './index.less';

const ROLE_LABEL = {
  admin: '管理员',
  teacher: '教师',
  user: '学生',
};

function buildEntries(role) {
  const entries = [
    { key: '/questionBank', title: '题库', desc: '浏览、搜索与维护全部题目', icon: <OrderedListOutlined /> },
    { key: '/questionGenerator', title: '组卷', desc: '按条件自动成卷或手动选题', icon: <FileAddOutlined /> },
    { key: '/questionGenHistory', title: '出题历史', desc: '查看历史试卷与出题报告', icon: <HistoryOutlined /> },
  ];
  if (role === 'user') {
    entries.push({ key: '/exam', title: '我的考试', desc: '待完成试卷与作答结果', icon: <FormOutlined /> });
    entries.push({ key: '/examReport', title: '学习报告', desc: '按章节与知识点查看得分率', icon: <BarChartOutlined /> });
  }
  if (role === 'teacher' || role === 'admin') {
    entries.push({ key: '/examManage', title: '考试管理', desc: '发布试卷、查看提交与班级报告', icon: <ScheduleOutlined /> });
    entries.push({ key: '/answerAudit', title: '答案治理', desc: '确认标准答案并抽检准确率', icon: <AuditOutlined /> });
  }
  if (role === 'admin') {
    entries.push({ key: '/aiConfig', title: 'AI 配置', desc: '调整模型参数、提示词与持久化', icon: <ApiOutlined /> });
  }
  return entries;
}

class Home extends React.Component {
  constructor(props) {
    super(props);
    this.state = {
      loading: true,
      error: null,
      questionCount: null,
      labelCount: null,
      aiStatus: null,
      todoCount: null,
      todoLabel: '待办',
    };
  }

  componentDidMount() {
    this.loadOverview();
    window.addEventListener('exam:ws', this.loadOverview);
  }

  componentWillUnmount() {
    window.removeEventListener('exam:ws', this.loadOverview);
  }

  loadOverview = () => {
    const { user_role } = this.props;
    this.setState({ loading: true, error: null });
    const statsTask = requestService.getEachChapterCount();
    const aiTask = requestService.getAiStatus();
    const todoTask = user_role === 'user'
      ? requestService.getStudentPapers()
      : (user_role === 'teacher' || user_role === 'admin')
        ? requestService.getExamPublishList()
        : Promise.resolve(null);

    Promise.all([
      statsTask.catch(() => null),
      aiTask.catch(() => null),
      todoTask.catch(() => null),
    ]).then(([stats, ai, todo]) => {
      let questionCount = null;
      let labelCount = null;
      if (stats && checkCode(stats) && Array.isArray(stats.data)) {
        labelCount = stats.data.length;
        questionCount = stats.data.reduce((sum, item) => sum + (Number(item.count) || 0), 0);
      }
      let todoCount = null;
      if (todo && checkCode(todo) && Array.isArray(todo.data)) {
        if (user_role === 'user') {
          todoCount = todo.data.filter(item => item.status === 'assigned').length;
        } else {
          todoCount = todo.data.length;
        }
      }
      const allFailed = !stats && !ai && !todo;
      this.setState({
        loading: false,
        error: allFailed ? '概览数据加载失败，请检查后端服务是否可用' : null,
        questionCount,
        labelCount,
        aiStatus: ai && checkCode(ai) ? ai.data : null,
        todoCount,
        todoLabel: user_role === 'user' ? '待完成考试' : '已发布试卷',
      });
    });
  };

  renderStats = () => {
    const { questionCount, labelCount, aiStatus, todoCount, todoLabel } = this.state;
    const aiEnabled = aiStatus && aiStatus.enabled;
    const stats = [
      {
        label: '题库题数',
        value: questionCount === null ? '-' : questionCount,
        hint: '全部题型合计',
      },
      {
        label: '知识点数',
        value: labelCount === null ? '-' : labelCount,
        hint: '按大知识点统计',
      },
      {
        label: 'AI 解析模式',
        value: aiStatus ? (aiEnabled ? '真实模型' : 'Mock 占位') : '-',
        hint: aiStatus && aiStatus.model ? `模型：${aiStatus.model}` : '登录后可见',
      },
      {
        label: todoLabel,
        value: todoCount === null ? '-' : todoCount,
        hint: '来自考试模块',
      },
    ];
    return (
      <Row gutter={[16, 16]}>
        {stats.map(item => (
          <Col xs={24} sm={12} xl={6} key={item.label}>
            <div className="tpg-stat-card">
              <div className="tpg-stat-card__label">{item.label}</div>
              <div className="tpg-stat-card__value">{item.value}</div>
              <div className="tpg-stat-card__hint">{item.hint}</div>
            </div>
          </Col>
        ))}
      </Row>
    );
  };

  renderEntries = () => {
    const entries = buildEntries(this.props.user_role);
    return (
      <div className={styles.entries}>
        {entries.map(item => (
          <button
            type="button"
            key={item.key}
            className={styles.entry}
            onClick={() => history.push(item.key)}
          >
            <span className={styles.entry_icon}>{item.icon}</span>
            <span className={styles.entry_main}>
              <span className={styles.entry_title}>{item.title}</span>
              <span className={styles.entry_desc}>{item.desc}</span>
            </span>
            <ArrowRightOutlined className={styles.entry_arrow} />
          </button>
        ))}
      </div>
    );
  };

  render() {
    const { username, user_role } = this.props;
    const { loading, error } = this.state;
    const roleText = ROLE_LABEL[user_role] || '用户';
    return (
      <PageShell
        title={`你好，${username || roleText}`}
        subtitle={`当前身份：${roleText} · 从这里进入题库、组卷、考试与 AI 配置`}
        extra={<Button onClick={this.loadOverview} loading={loading}>刷新概览</Button>}
        surface={false}
      >
        <DataState
          loading={loading}
          error={error}
          empty={false}
          onRetry={this.loadOverview}
        >
          <div className="tpg-surface">{this.renderStats()}</div>
          <div className="tpg-surface">
            <div className={styles.section_head}>
              <div>
                <div className={styles.section_title}>常用功能</div>
                <div className={styles.section_desc}>按当前角色展示可用入口</div>
              </div>
              <Tag color="blue">{roleText}</Tag>
            </div>
            {this.renderEntries()}
          </div>
        </DataState>
      </PageShell>
    );
  }
}

function mapStateToProps({ loginModel }) {
  const { username, user_role } = loginModel;
  return { username, user_role };
}

export default connect(mapStateToProps)(Home);
