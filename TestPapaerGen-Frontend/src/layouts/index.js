import React from 'react';
import { connect, history } from 'umi';
import { Alert, Button, ConfigProvider, Drawer, Menu, Spin } from 'antd';
import { BookOutlined, MenuOutlined, LogoutOutlined } from '@ant-design/icons';
import { navigation } from '../config/navigation';
import { subscribeRequests, clearRequestErrors } from '../config/request';
import { EmptyState } from '../components/platform';
import { installTheme } from '../theme';
import ExamSocket from '../components/ExamSocket';
installTheme();
class AppShell extends React.Component {
  state = { drawer: false, pending: 0, errors: {} };
  componentDidMount() {
    this.props.dispatch({type: 'loginModel/getLoginStatus'});
    this.unsubscribe = subscribeRequests(state => this.setState(state));
    this.unlisten = history.listen(() => clearRequestErrors());
  }
  componentWillUnmount() { if (this.unsubscribe) this.unsubscribe(); if (this.unlisten) this.unlisten(); }
  logout = async () => { await this.props.dispatch({type: 'loginModel/logout'}); history.push('/'); };
  render() {
    const path = this.props.location.pathname;
    const entry = navigation.find(item => item.path === path);
    const menu = <Menu mode="inline" selectedKeys={[path]} onClick={({key}) => { history.push(key); this.setState({drawer: false}); }}>
      {navigation.filter(item => !item.roles || item.roles.includes(this.props.user_role)).map(item => <Menu.Item key={item.path}>{item.label}</Menu.Item>)}
    </Menu>;
    const content = entry && entry.roles && !entry.roles.includes(this.props.user_role) ? <Alert type="warning" showIcon message="当前账号无权访问此页面" /> : this.props.children;
    const errors = Object.values(this.state.errors);
    return <ConfigProvider renderEmpty={() => <EmptyState />}>
      <React.Fragment>
      {path === '/' || path === '/login' ? content : <div className="app-shell">
        <a className="skip-link" href="#main-content">跳至正文</a>
        <aside className="app-sidebar"><div className="brand"><BookOutlined /><div>知卷<small>TEST PAPER GEN</small></div></div>{menu}</aside>
        <div className="app-main"><header className="app-topbar"><div className="action-row">
          <Button className="mobile-menu" aria-label="展开导航" icon={<MenuOutlined />} onClick={() => this.setState({drawer:true})} />
          <strong>{entry ? entry.label : '教学工作台'}</strong></div><div className="action-row"><span className="account-label">{this.props.username || '未登录'} · {this.props.user_role || '访客'}</span><Button icon={<LogoutOutlined />} onClick={this.logout}>退出登录</Button></div></header>
          <main id="main-content" className="app-content">
            {this.state.pending > 0 && <div className="request-pending" role="status"><Spin size="small" /> 正在同步数据…</div>}
            {errors.length > 0 && <Alert className="request-feedback" type="error" showIcon message="部分操作未完成" description={errors.join('；')} action={<Button onClick={() => window.location.reload()}>重新加载</Button>} />}
            <div className="app-page">{content}</div>
          </main>
        </div><Drawer title="知卷 · 导航" placement="left" visible={this.state.drawer} onClose={() => this.setState({drawer:false})}>{menu}</Drawer>
      </div>}
      {this.props.isLogin && this.props.user_role ? <ExamSocket /> : null}
      </React.Fragment>
    </ConfigProvider>;
  }
}
export default connect(({loginModel}) => ({username: loginModel.username, user_role: loginModel.user_role, isLogin: loginModel.isLogin}))(AppShell);
