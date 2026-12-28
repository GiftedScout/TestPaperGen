import React from 'react';
import { connect, history } from 'umi';
import { Alert, Button, Divider, Form, Input, message } from 'antd';
import { LockOutlined, LoginOutlined, UserOutlined } from '@ant-design/icons';
import styles from './index.less';
import RegisteredModal from './registeredModal';

const FEATURES = [
  { title: '题库与组卷', desc: '按章节、难度、题型自动成卷，支持 A/B 平行卷' },
  { title: 'AI 试题解析', desc: '一键生成解析，状态可筛选、结果可编辑' },
  { title: '在线考试闭环', desc: '发布、作答、自动判分与学习报告一体' },
];

class Login extends React.Component {
  constructor(props) {
    super(props);
    this.state = {
      modalVisible: false,
      submitting: false,
    };
  }

  componentDidMount() {
    this.props.dispatch({ type: 'loginModel/getLoginStatus' });
  }

  onSubmit = async values => {
    this.setState({ submitting: true });
    try {
      await this.props.dispatch({
        type: 'loginModel/login',
        payload: { username: values.username, password: values.password },
      });
    } finally {
      this.setState({ submitting: false });
    }
    setTimeout(() => {
      if (this.props.isLogin === true) {
        message.success(`欢迎回来，${this.props.username || ''}`);
        this.linkToPage();
      }
    }, 150);
  };

  logoutBtn = async () => {
    await this.props.dispatch({ type: 'loginModel/logout' });
  };

  linkToPage = () => {
    if (this.props.user_role === 'admin') {
      history.push('/admin');
    } else {
      history.push('/home');
    }
  };

  openRegister = () => this.setState({ modalVisible: true });

  closeRegister = () => this.setState({ modalVisible: false });

  renderLoggedIn = () => {
    const { isLogin, username, user_role } = this.props;
    if (isLogin !== true) {
      return null;
    }
    return (
      <Alert
        type="success"
        showIcon
        className={styles.login_tip}
        message={`${username || ''} 已登录（${user_role || '未知角色'}）`}
        description={(
          <span>
            可以直接进入系统，或
            <Button type="link" size="small" onClick={this.logoutBtn}>注销后切换账号</Button>
          </span>
        )}
        action={(
          <Button size="small" type="primary" onClick={this.linkToPage}>进入系统</Button>
        )}
      />
    );
  };

  render() {
    return (
      <div className={styles.shell}>
        <section className={styles.brand}>
          <div className={styles.brand_inner}>
            <div className={styles.brand_mark}>卷</div>
            <h1 className={styles.brand_title}>在线组卷系统</h1>
            <p className={styles.brand_sub}>TestPaperGen · 题库、组卷、考试与 AI 解析</p>
            <ul className={styles.brand_features}>
              {FEATURES.map(item => (
                <li key={item.title}>
                  <span className={styles.brand_feature_title}>{item.title}</span>
                  <span className={styles.brand_feature_desc}>{item.desc}</span>
                </li>
              ))}
            </ul>
            <div className={styles.brand_foot}>课程项目 · 前后端分离 · 同源部署</div>
          </div>
        </section>

        <section className={styles.panel}>
          <div className={styles.card}>
            <div className={styles.card_head}>
              <h2>登录</h2>
              <p>使用教工编号或学号登录，账号需管理员审批后启用</p>
            </div>

            {this.renderLoggedIn()}

            <Form name="login" layout="vertical" onFinish={this.onSubmit} requiredMark={false}>
              <Form.Item
                name="username"
                label="账号"
                rules={[{ required: true, message: '请输入教工编号或学号' }]}
              >
                <Input
                  size="large"
                  autoComplete="username"
                  prefix={<UserOutlined />}
                  placeholder="教工编号 / 学号"
                />
              </Form.Item>
              <Form.Item
                name="password"
                label="密码"
                rules={[{ required: true, message: '请输入密码' }]}
              >
                <Input.Password
                  size="large"
                  autoComplete="current-password"
                  prefix={<LockOutlined />}
                  placeholder="登录密码"
                />
              </Form.Item>
              <Form.Item className={styles.actions}>
                <Button
                  type="primary"
                  htmlType="submit"
                  size="large"
                  block
                  loading={this.state.submitting}
                  icon={<LoginOutlined />}
                >
                  登录
                </Button>
              </Form.Item>
            </Form>

            <Divider plain className={styles.divider}>还没有账号</Divider>
            <Button block onClick={this.openRegister}>申请注册</Button>
            <div className={styles.card_foot}>
              注册申请提交后需管理员审批；忘记密码请联系管理员重置。
            </div>
          </div>
        </section>

        <RegisteredModal
          visible={this.state.modalVisible}
          hide={this.closeRegister}
          dispatch={this.props.dispatch}
        />
      </div>
    );
  }
}

function mapStateToProps({ loginModel }) {
  const { isLogin, username, user_role } = loginModel;
  return { isLogin, username, user_role };
}

export default connect(mapStateToProps)(Login);
