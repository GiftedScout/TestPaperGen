import React from 'react';
import { connect, history } from 'umi';
import { Alert, Button, Form, Input } from 'antd';
import { BookOutlined, LockOutlined, UserOutlined } from '@ant-design/icons';
import RegisteredModal from './registeredModal';
class Login extends React.Component {
  state = { modalVisible:false, submitting:false };
  onSubmit = async values => {
    this.setState({submitting:true});
    try { await this.props.dispatch({type:'loginModel/login', payload:values});
      if (this.props.isLogin) history.push(this.props.user_role === 'admin' ? '/admin' : '/home');
    } finally { this.setState({submitting:false}); }
  };
  render() {
    return <div className="login-page"><section className="login-story"><div className="eyebrow"><BookOutlined /> TEST PAPER GEN / 知卷</div><h1>每一份试卷，<br />都值得用心编排。</h1><p>连接题库、教学目标与解析，让出卷更清晰，让备课更从容。</p></section>
      <section className="login-form-wrap"><div className="login-form"><div className="eyebrow">WELCOME BACK</div><h2>登录教学工作台</h2><p className="muted">使用已审核的账号继续。</p>
        {this.props.isLogin && <Alert type="success" showIcon message={`已登录：${this.props.username}`} action={<Button onClick={() => history.push('/home')}>进入工作台</Button>} />}
        <Form layout="vertical" onFinish={this.onSubmit} requiredMark={false}>
          <Form.Item label="账号" name="username" rules={[{required:true,message:'请输入账号'}]}><Input prefix={<UserOutlined />} autoComplete="username" /></Form.Item>
          <Form.Item label="密码" name="password" rules={[{required:true,message:'请输入密码'}]}><Input.Password prefix={<LockOutlined />} autoComplete="current-password" /></Form.Item>
          <Button type="primary" htmlType="submit" block loading={this.state.submitting}>登录</Button>
          <Button type="link" onClick={() => this.setState({modalVisible:true})}>还没有账号？提交注册申请</Button>
        </Form>
        <RegisteredModal visible={this.state.modalVisible} hide={() => this.setState({modalVisible:false})} dispatch={this.props.dispatch} />
      </div></section></div>;
  }
}
export default connect(({loginModel}) => loginModel)(Login);
