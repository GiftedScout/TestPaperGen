import tokens from '../theme';
import React from 'react';
import { Alert, Button, Input, message, Modal, Spin, Tag } from 'antd';
import moment from 'moment';
import { checkCode } from '../utils/myUtils';
import * as requestService from '../services/requestServices';

const { TextArea } = Input;

/**
 * AI 解析弹窗。
 * 功能：查看解析 / 一键生成 / 手动编辑保存。
 * 生成失败时展示后端友好提示，不影响题库其他操作。
 */
class AiAnalysisModal extends React.Component {
  constructor(props) {
    super(props);
    this.state = {
      loading: false,   // 生成中
      saving: false,    // 保存中
      editing: false,   // 编辑态
      draft: '',        // 编辑中的解析草稿
      error: '',        // 生成失败原因（直接展示在弹窗内，避免"看起来是空的"）
    };
  }

  componentDidUpdate(prevProps) {
    // 每次打开弹窗时重置编辑态，载入当前题目解析
    if (!prevProps.visible && this.props.visible) {
      this.setState({ editing: false, error: '', draft: this.props.question ? (this.props.question.analysis || '') : '' });
    }
  }

  // 一键生成解析
  handleGenerate = () => {
    const question = this.props.question;
    if (!question) return;
    this.setState({ loading: true, error: '' });
    requestService.generateAnalysis({ questionId: question.id })
      .then(res => {
        if (checkCode(res) && res.data && res.data.analysis) {
          message.success('解析生成成功');
          this.setState({ draft: res.data.analysis, editing: false, error: '' });
          if (this.props.onGenerated) {
            this.props.onGenerated(res.data);
          }
        } else {
          const msg = (res && res.msg) || '解析生成失败：后端未返回解析内容';
          message.error(msg);
          this.setState({ error: msg });
        }
      })
      .catch(e => {
        console.log(e);
        const msg = '解析生成失败，请检查网络或「AI 配置」中的地址、密钥与模型';
        message.error(msg);
        this.setState({ error: msg });
      })
      .finally(() => this.setState({ loading: false }));
  };

  // 保存手动编辑的解析
  handleSave = () => {
    const question = this.props.question;
    if (!question) return;
    if (!this.state.draft || !this.state.draft.trim()) {
      message.warning('解析内容不能为空');
      return;
    }
    this.setState({ saving: true });
    requestService.updateAnalysis({ id: question.id, analysis: this.state.draft })
      .then(res => {
        if (checkCode(res)) {
          message.success('保存成功');
          this.setState({ editing: false });
          if (this.props.onGenerated) {
            this.props.onGenerated({ ...question, analysis: this.state.draft });
          }
        } else {
          message.error(res.msg || '保存失败');
        }
      })
      .catch(e => {
        console.log(e);
        message.error('保存失败，请检查网络');
      })
      .finally(() => this.setState({ saving: false }));
  };

  render() {
    const { visible, question, onCancel } = this.props;
    const { loading, saving, editing, draft, error } = this.state;
    // 生成/保存成功后弹窗内的 props 可能尚未流动到位，这里以草稿优先，保证结果立即可见
    const currentText = (draft && draft.trim()) ? draft : ((question && question.analysis) || '');
    const hasAnalysis = !!currentText;

    return (
      <Modal
        title={question ? `试题解析 - #${question.id}` : '试题解析'}
        visible={visible}
        onCancel={onCancel}
        footer={[
          <Button key="close" onClick={onCancel}>关闭</Button>,
          <Button key="edit" onClick={() => this.setState({ editing: true })} disabled={!hasAnalysis || editing}>
            手动编辑
          </Button>,
          <Button key="generate" type="primary" loading={loading} onClick={this.handleGenerate}>
            {loading ? '生成中...' : 'AI 生成解析'}
          </Button>,
        ]}
        width={640}
      >
        <Spin spinning={loading}>
          {error ? (
            <Alert
              type="error"
              showIcon
              message="解析生成失败"
              description={error}
              style={{ marginBottom: 'var(--spaceSm)' }}
            />
          ) : null}
          <div style={{ marginBottom: 'var(--spaceSm)' }}>
            <Tag color="blue">{question ? question.topic_type : ''}</Tag>
            {question && question.analysis_status === 1 && question.analysis_update_time ?
              <span style={{ color: tokens.muted, fontSize: '0.85em' }}>
                更新于 {moment(question.analysis_update_time).format('YYYY-MM-DD HH:mm:ss')}
              </span> : null}
          </div>
          {editing ? (
            <TextArea
              value={draft}
              onChange={e => this.setState({ draft: e.target.value })}
              rows={10}
              placeholder="请输入试题解析"
            />
          ) : (
            <div style={{
              minHeight: 120,
              padding: 'var(--spacing12) var(--spacing16)',
              background: tokens.background,
              border: '1px solid var(--border)',
              borderRadius: 4,
              whiteSpace: 'pre-wrap',
              lineHeight: 1.8,
            }}>
              {hasAnalysis ? currentText :
                <span style={{ color: tokens.muted }}>暂无解析，点击「AI 生成解析」一键生成。</span>}
            </div>
          )}
          {editing ? (
            <div style={{ marginTop: 'var(--spaceSm)', textAlign: 'right' }}>
              <Button style={{ marginRight: 'var(--spaceSm)' }} onClick={() => this.setState({ editing: false, draft: question ? (question.analysis || '') : '' })}>
                取消
              </Button>
              <Button type="primary" loading={saving} onClick={this.handleSave}>保存</Button>
            </div>
          ) : null}
        </Spin>
      </Modal>
    );
  }
}

export default AiAnalysisModal;
