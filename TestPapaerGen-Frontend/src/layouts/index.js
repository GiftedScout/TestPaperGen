import React from 'react';
import { connect, history } from 'umi';
import { ConfigProvider, Empty, Menu, Tag } from 'antd';
import {
  HomeOutlined,
  OrderedListOutlined,
  EditOutlined,
  FileAddOutlined,
  HistoryOutlined,
  UserOutlined,
  ApiOutlined,
  FormOutlined,
  BarChartOutlined,
  ScheduleOutlined,
  SafetyCertificateOutlined,
  DashboardOutlined,
  LogoutOutlined,
} from '@ant-design/icons';
import ExamSocket from '../components/ExamSocket';

const ROLE_LABEL = {
  admin: '管理员',
  teacher: '教师',
  user: '学生',
};

/**
 * 全局布局外壳（任务包 B1）。
 * 统一品牌区、导航、用户区与内容区域；业务页只负责 PageShell + 内容。
 * 权限与菜单项沿用原有角色规则，仅调整了「管理员首页」的判断写法（原实现漏了斜杠）。
 */
class TopMenu extends React.Component {
  componentDidMount() {
    this.props.dispatch({ type: 'loginModel/getLoginStatus' });
  }

  navigate = key => {
    if (history.location.pathname !== key) {
      history.push(key);
    }
  };

  buildItems = () => {
    const { user_role } = this.props;
    const items = [
      { key: '/home', icon: <HomeOutlined />, label: '首页' },
      { key: '/questionBank', icon: <OrderedListOutlined />, label: '试题库' },
      { key: '/questionEdit', icon: <EditOutlined />, label: '添加或修改' },
      { key: '/questionGenerator', icon: <FileAddOutlined />, label: '组卷' },
      { key: '/questionGenHistory', icon: <HistoryOutlined />, label: '出题历史' },
    ];

    if (user_role === 'user') {
      items.push(
        { key: '/exam', icon: <FormOutlined />, label: '我的考试' },
        { key: '/examReport', icon: <BarChartOutlined />, label: '学习报告' }
      );
    }
    if (user_role === 'teacher' || user_role === 'admin') {
      items.push(
        { key: '/examManage', icon: <ScheduleOutlined />, label: '考试管理' },
        { key: '/answerAudit', icon: <SafetyCertificateOutlined />, label: '答案治理' }
      );
    }
    if (user_role === 'admin') {
      items.unshift({ key: '/admin', icon: <DashboardOutlined />, label: '管理员首页' });
      items.push({ key: '/aiConfig', icon: <ApiOutlined />, label: 'AI 配置' });
    }
    items.push({ key: '/login', icon: <LogoutOutlined />, label: '退出' });
    return items;
  };

  render() {
    return (
      <ConfigProvider
        renderEmpty={() => (
          <div className="tpg-state">
            <Empty description="暂无数据" />
          </div>
        )}
      >
        {this.renderLayout()}
      </ConfigProvider>
    );
  }

  renderLayout() {
    const { pathname } = history.location;
    const { children, isLogin, user_role, username } = this.props;

    // 登录页不显示全局导航，由登录页自身承担第一印象
    if (pathname === '/') {
      return (
        <div>
          {children}
          {isLogin && user_role ? <ExamSocket /> : null}
        </div>
      );
    }

    return (
      <div>
        <header className="tpg-header">
          <div className="tpg-header__inner">
            <div className="tpg-brand" onClick={() => this.navigate('/home')}>
              <span className="tpg-brand__mark">卷</span>
              <span>组卷系统</span>
            </div>
            <div className="tpg-header__menu">
              <Menu
                items={this.buildItems()}
                mode="horizontal"
                theme="dark"
                onClick={e => this.navigate(e.key)}
                selectedKeys={[pathname]}
                overflowedIndicator={<span>更多</span>}
              />
            </div>
            <div className="tpg-header__user">
              <UserOutlined />
              <span>{username || '未登录'}</span>
              {user_role ? <Tag color="blue">{ROLE_LABEL[user_role] || user_role}</Tag> : null}
            </div>
          </div>
        </header>
        <main id="contents" className="tpg-page">{children}</main>
        {isLogin && user_role ? <ExamSocket /> : null}
      </div>
    );
  }
}

function mapStateToProps({ loginModel }) {
  const { username, user_role, isLogin } = loginModel;
  return { username, user_role, isLogin };
}

export default connect(mapStateToProps)(TopMenu);
