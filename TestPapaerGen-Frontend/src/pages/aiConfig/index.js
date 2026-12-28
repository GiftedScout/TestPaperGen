import React from 'react';
import { connect } from 'umi';
import { Alert } from 'antd';
import PageShell from '../../components/PageShell';
import AiConfigPanel from '../../components/AiConfigPanel';

/**
 * AI 配置页（仅管理员）。
 * 页面本身只做权限提示与外壳，参数治理逻辑全部在 AiConfigPanel 内。
 */
class AiConfig extends React.Component {
  render() {
    const { user_role } = this.props;
    if (user_role !== 'admin') {
      return (
        <PageShell title="AI 配置" subtitle="仅管理员可访问">
          <Alert
            type="warning"
            showIcon
            message="权限不足"
            description="当前账号不是管理员，无法查看或修改 AI 参数。请联系管理员处理。"
          />
        </PageShell>
      );
    }
    return (
      <PageShell
        title="AI 配置"
        subtitle="调用链上全部参数、生效来源、提示词与加密持久化"
        surface={false}
      >
        <AiConfigPanel />
      </PageShell>
    );
  }
}

export default connect(({ loginModel }) => ({ user_role: loginModel.user_role }))(AiConfig);
