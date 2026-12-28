import React from 'react';
import {
  Alert,
  Button,
  Input,
  InputNumber,
  Popconfirm,
  Select,
  Space,
  Switch,
  Table,
  Tabs,
  Tag,
  Tooltip,
  message,
} from 'antd';
import {
  CloudDownloadOutlined,
  EyeOutlined,
  ReloadOutlined,
  SaveOutlined,
  ThunderboltOutlined,
  UndoOutlined,
} from '@ant-design/icons';
import DataState from './DataState';
import * as requestService from '../services/requestServices';

const { TextArea } = Input;

const SOURCE_META = {
  runtime: { color: 'blue', text: '本次运行内修改' },
  disk: { color: 'green', text: '磁盘持久化' },
  env: { color: 'orange', text: '环境变量' },
  config: { color: 'default', text: '配置文件' },
};

const CATEGORY_META = {
  ok: { color: 'green', text: '连接正常' },
  config: { color: 'orange', text: '参数不完整' },
  auth: { color: 'red', text: '密钥无效或无权限' },
  not_found: { color: 'volcano', text: '地址或模型不存在' },
  rate_limit: { color: 'gold', text: '限流或额度不足' },
  server: { color: 'red', text: '模型服务端异常' },
  network: { color: 'purple', text: '地址不可达' },
  timeout: { color: 'purple', text: '请求超时' },
  empty: { color: 'default', text: '返回内容为空' },
  unknown: { color: 'default', text: '未知错误' },
};

const ACTION_LABEL = {
  update: '修改参数',
  reset: '恢复单项默认',
  'reset-all': '整页恢复默认',
};

/**
 * AI 参数治理面板（任务包 B2 / B3）。
 *
 * 能力：全部参数可见可改、来源标注、单页/单项恢复默认、变更历史、
 * 提示词真实题目预览、可区分的连通性验证、模型列表拉取。
 * 安全：密钥不回显明文、不写浏览器存储；保存后立即清空输入框；
 *       后端对非管理员二次校验并返回 403。
 */
class AiConfigPanel extends React.Component {
  constructor(props) {
    super(props);
    this.state = {
      loading: true,
      error: null,
      view: null,
      formValues: {},
      apiKeyInput: '',
      saving: false,
      activeTab: 'params',
      promptDraft: '',
      promptQuestionId: null,
      previewLoading: false,
      previewResult: null,
      historyLoading: false,
      historyLoaded: false,
      history: [],
      testBaseUrl: '',
      testModel: '',
      testApiKey: '',
      testing: false,
      testResult: null,
      modelsLoading: false,
      models: [],
    };
  }

  componentDidMount() {
    this.loadView();
  }

  loadView = () => {
    this.setState({ loading: true, error: null });
    requestService.getAiConfigView()
      .then(res => {
        if (res && res.code === 200 && res.data) {
          const view = res.data;
          const formValues = {};
          (view.fields || []).forEach(field => {
            formValues[field.key] = field.secret ? '' : field.value;
          });
          const promptField = (view.fields || []).find(field => field.key === 'promptTemplate');
          this.setState({
            loading: false,
            view,
            formValues,
            apiKeyInput: '',
            promptDraft: promptField ? promptField.value : '',
            testBaseUrl: '',
            testModel: '',
          });
        } else {
          this.setState({
            loading: false,
            error: (res && res.msg) || (res && res.code === 403 ? '仅管理员可访问 AI 配置' : '加载失败'),
          });
        }
      })
      .catch(e => this.setState({ loading: false, error: (e && e.message) || '网络异常' }));
  };

  fieldOf = key => {
    const { view } = this.state;
    if (!view || !view.fields) {
      return null;
    }
    return view.fields.find(field => field.key === key) || null;
  };

  setValue = (key, value) => {
    this.setState(prev => ({ formValues: { ...prev.formValues, [key]: value } }));
  };

  buildPayload = () => {
    const { view, formValues, apiKeyInput } = this.state;
    const payload = {};
    (view.fields || []).forEach(field => {
      if (field.secret) {
        return;
      }
      const next = formValues[field.key];
      if (next !== undefined && String(next) !== String(field.value)) {
        payload[field.key] = String(next);
      }
    });
    if (apiKeyInput.trim()) {
      payload.apiKey = apiKeyInput.trim();
    }
    return payload;
  };

  handleSave = () => {
    const payload = this.buildPayload();
    if (Object.keys(payload).length === 0) {
      message.info('没有需要保存的修改');
      return;
    }
    this.setState({ saving: true });
    requestService.saveAiConfig(payload)
      .then(res => {
        if (res && res.code === 200) {
          message.success(res.msg || '已保存并生效');
          this.setState({ apiKeyInput: '' });
          this.loadView();
          if (this.props.onSaved) {
            this.props.onSaved(res.data);
          }
        } else {
          message.error((res && res.msg) || '保存失败');
        }
      })
      .catch(e => message.error((e && e.message) || '保存失败，请检查网络或权限'))
      .finally(() => this.setState({ saving: false }));
  };

  handleReset = key => {
    requestService.resetAiConfig({ keys: [key] })
      .then(res => {
        if (res && res.code === 200) {
          message.success('已恢复默认值');
          this.loadView();
        } else {
          message.error((res && res.msg) || '恢复默认失败');
        }
      })
      .catch(() => message.error('恢复默认失败，请稍后重试'));
  };

  handleResetAll = () => {
    requestService.resetAiConfig({ all: true })
      .then(res => {
        if (res && res.code === 200) {
          message.success('已整页恢复默认值');
          this.loadView();
        } else {
          message.error((res && res.msg) || '恢复默认失败');
        }
      })
      .catch(() => message.error('恢复默认失败，请稍后重试'));
  };

  handleTest = () => {
    const { testBaseUrl, testModel, testApiKey } = this.state;
    const payload = {};
    if (testBaseUrl.trim()) {
      payload.baseUrl = testBaseUrl.trim();
    }
    if (testModel.trim()) {
      payload.model = testModel.trim();
    }
    if (testApiKey.trim()) {
      payload.apiKey = testApiKey.trim();
    }
    this.setState({ testing: true, testResult: null });
    requestService.testAiConnection(payload)
      .then(res => {
        if (res && res.code === 200) {
          this.setState({ testResult: res.data });
          if (res.data && res.data.ok) {
            message.success('连接正常');
          }
        } else {
          this.setState({
            testResult: { ok: false, category: 'config', error: (res && res.msg) || '测试失败' },
          });
        }
      })
      .catch(e => this.setState({
        testResult: { ok: false, category: 'network', error: (e && e.message) || '网络异常' },
      }))
      .finally(() => this.setState({ testing: false }));
  };

  handleFetchModels = () => {
    const { testBaseUrl, testApiKey } = this.state;
    const payload = {};
    if (testBaseUrl.trim()) {
      payload.baseUrl = testBaseUrl.trim();
    }
    if (testApiKey.trim()) {
      payload.apiKey = testApiKey.trim();
    }
    this.setState({ modelsLoading: true });
    requestService.listAiModels(payload)
      .then(res => {
        if (res && res.code === 200) {
          const list = (res.data || []).map(item => ({ label: item.id, value: item.id }));
          this.setState({ models: list });
          message.success(list.length ? `获取到 ${list.length} 个模型` : '接口未返回模型');
        } else {
          message.error((res && res.msg) || '模型列表获取失败');
        }
      })
      .catch(() => message.error('模型列表获取失败，请检查地址与密钥'))
      .finally(() => this.setState({ modelsLoading: false }));
  };

  handlePreview = () => {
    const { promptDraft, promptQuestionId } = this.state;
    this.setState({ previewLoading: true, previewResult: null });
    requestService.previewAiPrompt({
      promptTemplate: promptDraft,
      questionId: promptQuestionId || undefined,
    })
      .then(res => {
        if (res && res.code === 200) {
          this.setState({ previewResult: res.data });
        } else {
          message.error((res && res.msg) || '预览失败');
        }
      })
      .catch(e => message.error((e && e.message) || '预览失败'))
      .finally(() => this.setState({ previewLoading: false }));
  };

  loadHistory = () => {
    if (this.state.historyLoading) {
      return;
    }
    this.setState({ historyLoading: true });
    requestService.getAiConfigHistory()
      .then(res => {
        this.setState({
          historyLoading: false,
          historyLoaded: true,
          history: res && res.code === 200 && Array.isArray(res.data) ? res.data : [],
        });
      })
      .catch(() => this.setState({ historyLoading: false, historyLoaded: true, history: [] }));
  };

  handleTabChange = key => {
    this.setState({ activeTab: key });
    if (key === 'history' && !this.state.historyLoaded) {
      this.loadHistory();
    }
  };

  insertPlaceholder = token => {
    this.setState(prev => ({ promptDraft: `${prev.promptDraft || ''}${token}` }));
  };

  renderStatus = () => {
    const { view } = this.state;
    if (!view) {
      return null;
    }
    return (
      <div className="tpg-surface" style={{ marginBottom: 16 }}>
        <Space size="large" wrap>
          <span>
            当前模式：
            <Tag color={view.enabled ? 'green' : 'default'}>{view.enabled ? '真实模型' : 'Mock 占位'}</Tag>
          </span>
          <span>
            密钥：{view.apiKeyConfigured
              ? <span className="tpg-mono">{view.apiKeyMasked}</span>
              : <Tag>未配置</Tag>}
          </span>
          <span>
            配置文件：<span className="tpg-mono">{view.configDir}</span>
            {view.configFilePresent ? <Tag color="green" style={{ marginLeft: 6 }}>已落盘</Tag>
              : <Tag style={{ marginLeft: 6 }}>未生成</Tag>}
          </span>
          <span>最近写入：{view.updatedAt || '-'}</span>
        </Space>
        {view.lastWarning ? (
          <Alert
            style={{ marginTop: 12 }}
            type="error"
            showIcon
            message="配置文件异常，已降级启动"
            description={view.lastWarning}
          />
        ) : null}
      </div>
    );
  };

  renderFieldEditor = field => {
    const { formValues, apiKeyInput, models } = this.state;
    if (field.key === 'apiKey') {
      return (
        <Input.Password
          value={apiKeyInput}
          autoComplete="new-password"
          placeholder={field.displayValue ? `已配置 ${field.displayValue}，留空不修改` : 'sk-...'}
          onChange={e => this.setState({ apiKeyInput: e.target.value })}
        />
      );
    }
    if (field.type === 'boolean') {
      return (
        <Switch
          checked={String(formValues[field.key]) === 'true'}
          onChange={checked => this.setValue(field.key, checked ? 'true' : 'false')}
        />
      );
    }
    if (field.type === 'int' || field.type === 'double') {
      return (
        <InputNumber
          style={{ width: '100%' }}
          step={field.type === 'double' ? 0.1 : 100}
          value={formValues[field.key] === '' ? undefined : Number(formValues[field.key])}
          onChange={value => this.setValue(field.key, value === null || value === undefined ? '' : String(value))}
        />
      );
    }
    if (field.key === 'provider') {
      return (
        <Select
          style={{ width: '100%' }}
          value={formValues[field.key]}
          onChange={value => this.setValue(field.key, value)}
          options={(this.state.view.providers || ['openai-compatible']).map(item => ({ label: item, value: item }))}
        />
      );
    }
    if (field.key === 'model') {
      return (
        <Select
          showSearch
          style={{ width: '100%' }}
          value={formValues[field.key] || undefined}
          placeholder="从模型列表选择，或在下方输入"
          options={models}
          onChange={value => this.setValue(field.key, value || '')}
          notFoundContent="先到「连接验证」拉取模型列表"
          dropdownRender={menu => (
            <div>
              {menu}
              <div style={{ padding: 8 }}>
                <Input
                  placeholder="手动输入模型名后回车"
                  onPressEnter={e => this.setValue(field.key, e.target.value.trim())}
                />
              </div>
            </div>
          )}
        />
      );
    }
    if (field.key === 'promptTemplate') {
      return (
        <Space direction="vertical" style={{ width: '100%' }}>
          <span className="tpg-mono">提示词全文在「提示词」标签页编辑与预览</span>
          <Button size="small" type="link" onClick={() => this.handleTabChange('prompt')}>
            前往编辑
          </Button>
        </Space>
      );
    }
    return (
      <Input
        value={formValues[field.key] || ''}
        onChange={e => this.setValue(field.key, e.target.value)}
      />
    );
  };

  renderParams = () => {
    const { view } = this.state;
    const columns = [
      {
        title: '参数',
        dataIndex: 'label',
        key: 'label',
        width: 190,
        render: (text, field) => (
          <Space direction="vertical" size={0}>
            <span style={{ fontWeight: 500 }}>{text}</span>
            <span className="tpg-mono">{field.key}</span>
          </Space>
        ),
      },
      {
        title: '当前值',
        key: 'value',
        width: 300,
        render: (text, field) => this.renderFieldEditor(field),
      },
      {
        title: '来源',
        key: 'source',
        width: 150,
        render: (text, field) => {
          const meta = SOURCE_META[field.source] || SOURCE_META.config;
          return (
            <Space direction="vertical" size={0}>
              <Tag color={meta.color}>{meta.text}</Tag>
              {field.persisted ? <span style={{ fontSize: 12, color: 'var(--tpg-text-muted)' }}>已写入磁盘</span> : null}
            </Space>
          );
        },
      },
      {
        title: '默认值',
        dataIndex: 'defaultValue',
        key: 'defaultValue',
        width: 180,
        render: text => <span className="tpg-mono">{text || '（空）'}</span>,
      },
      {
        title: '说明',
        dataIndex: 'description',
        key: 'description',
        render: text => <span style={{ fontSize: 12, color: 'var(--tpg-text-muted)' }}>{text}</span>,
      },
      {
        title: '操作',
        key: 'action',
        width: 110,
        render: (text, field) => (
          <Popconfirm
            title="恢复为配置文件/环境变量的默认值？"
            onConfirm={() => this.handleReset(field.key)}
          >
            <Button size="small" icon={<UndoOutlined />}>恢复默认</Button>
          </Popconfirm>
        ),
      },
    ];
    return (
      <div className="tpg-surface">
        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 16 }}
          message="这里的每一项都是运行时真正生效的参数"
          description="来源优先级：本次运行内修改 > 磁盘持久化 > 环境变量 > 配置文件。密钥只写后端并加密落盘，界面与日志不出现明文。"
        />
        <Table
          rowKey="key"
          size="middle"
          columns={columns}
          dataSource={view.fields || []}
          pagination={false}
          scroll={{ x: 1080 }}
        />
        <div style={{ marginTop: 16 }}>
          <Space>
            <Button type="primary" icon={<SaveOutlined />} loading={this.state.saving} onClick={this.handleSave}>
              保存并生效
            </Button>
            <Popconfirm title="整页恢复默认？已持久化的修改会被清除。" onConfirm={this.handleResetAll}>
              <Button icon={<ReloadOutlined />}>整页恢复默认</Button>
            </Popconfirm>
            <Button onClick={this.loadView}>重新读取</Button>
          </Space>
        </div>
      </div>
    );
  };

  renderPrompt = () => {
    const { view, promptDraft, promptQuestionId, previewLoading, previewResult } = this.state;
    const placeholders = (view && view.promptPlaceholders) || [];
    return (
      <div className="tpg-surface">
        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 16 }}
          message="预览使用与正式调用相同的渲染逻辑"
          description="预览文本就是实际发送给模型的 user 消息；占位符集合与代码一致。"
        />
        <div style={{ marginBottom: 8, color: 'var(--tpg-text-secondary)' }}>提示词模板</div>
        <TextArea
          rows={9}
          value={promptDraft}
          onChange={e => this.setState({ promptDraft: e.target.value })}
        />
        <div style={{ margin: '12px 0' }}>
          <Space wrap>
            <span style={{ color: 'var(--tpg-text-muted)' }}>插入占位符：</span>
            {placeholders.map(token => (
              <Button key={token} size="small" onClick={() => this.insertPlaceholder(`{${token}}`)}>
                {`{${token}}`}
              </Button>
            ))}
          </Space>
        </div>

        {previewResult && previewResult.unknownPlaceholders && previewResult.unknownPlaceholders.length > 0 ? (
          <Alert
            type="warning"
            showIcon
            style={{ marginBottom: 12 }}
            message={`存在不支持的占位符：${previewResult.unknownPlaceholders.join('、')}`}
            description="保存时会被拒绝，请改用上面列出的占位符。"
          />
        ) : null}

        <Space wrap style={{ marginBottom: 12 }}>
          <span style={{ color: 'var(--tpg-text-muted)' }}>题目 ID：</span>
          <InputNumber
            min={1}
            placeholder="留空取题库第一题"
            value={promptQuestionId}
            onChange={value => this.setState({ promptQuestionId: value })}
          />
          <Button icon={<EyeOutlined />} loading={previewLoading} onClick={this.handlePreview}>
            用真实题目预览
          </Button>
          <Button
            type="primary"
            icon={<SaveOutlined />}
            loading={this.state.saving}
            onClick={() => {
              this.setState({ saving: true });
              requestService.saveAiConfig({ promptTemplate: promptDraft })
                .then(res => {
                  if (res && res.code === 200) {
                    message.success('提示词已保存并生效');
                    this.loadView();
                  } else {
                    message.error((res && res.msg) || '保存失败');
                  }
                })
                .catch(() => message.error('保存失败，请稍后重试'))
                .finally(() => this.setState({ saving: false }));
            }}
          >
            保存提示词
          </Button>
        </Space>

        {previewResult ? (
          <div>
            <div style={{ marginBottom: 8, color: 'var(--tpg-text-secondary)' }}>
              预览题目：
              {previewResult.question
                ? <span className="tpg-mono">
                    #{previewResult.question.id} [{previewResult.question.topicType}] {previewResult.question.topic}
                  </span>
                : <Tag>题库为空</Tag>}
            </div>
            <TextArea rows={10} readOnly value={previewResult.rendered || ''} />
            {previewResult.notice ? (
              <div style={{ marginTop: 8, color: 'var(--tpg-text-muted)' }}>{previewResult.notice}</div>
            ) : null}
          </div>
        ) : null}
      </div>
    );
  };

  renderTest = () => {
    const { view, testBaseUrl, testModel, testApiKey, testing, testResult, modelsLoading, models } = this.state;
    const meta = testResult ? (CATEGORY_META[testResult.category] || CATEGORY_META.unknown) : null;
    return (
      <div className="tpg-surface">
        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 16 }}
          message="验证当前配置或临时参数，不保存"
          description="留空表示使用当前生效值。失败会区分密钥无效、地址不可达、限流、服务端异常等。"
        />
        <Space direction="vertical" style={{ width: '100%', maxWidth: 560 }} size="middle">
          <div>
            <div style={{ marginBottom: 4 }}>接口地址</div>
            <Input
              value={testBaseUrl}
              placeholder={view && view.baseUrl ? `当前：${view.baseUrl}` : 'https://api.deepseek.com/v1'}
              onChange={e => this.setState({ testBaseUrl: e.target.value })}
            />
          </div>
          <div>
            <div style={{ marginBottom: 4 }}>模型</div>
            <Space.Compact style={{ width: '100%' }}>
              <Input
                style={{ width: '100%' }}
                value={testModel}
                placeholder={view && view.model ? `当前：${view.model}` : 'deepseek-chat'}
                onChange={e => this.setState({ testModel: e.target.value })}
              />
              <Button icon={<CloudDownloadOutlined />} loading={modelsLoading} onClick={this.handleFetchModels}>
                拉取模型
              </Button>
            </Space.Compact>
            {models.length ? (
              <Select
                style={{ width: '100%', marginTop: 8 }}
                placeholder="从拉取结果选择"
                options={models}
                value={testModel || undefined}
                onChange={value => this.setState({ testModel: value })}
              />
            ) : null}
          </div>
          <div>
            <div style={{ marginBottom: 4 }}>API Key</div>
            <Input.Password
              value={testApiKey}
              autoComplete="new-password"
              placeholder={view && view.apiKeyConfigured ? `当前：${view.apiKeyMasked}，留空使用当前值` : 'sk-...'}
              onChange={e => this.setState({ testApiKey: e.target.value })}
            />
          </div>
          <Space>
            <Button type="primary" icon={<ThunderboltOutlined />} loading={testing} onClick={this.handleTest}>
              测试连接
            </Button>
          </Space>
        </Space>

        {testResult ? (
          <Alert
            style={{ marginTop: 16 }}
            type={testResult.ok ? 'success' : 'error'}
            showIcon
            message={testResult.ok
              ? `连接正常，耗时 ${testResult.latencyMs} ms（模型 ${testResult.model}）`
              : `${meta.text}${testResult.latencyMs ? `，耗时 ${testResult.latencyMs} ms` : ''}`}
            description={(
              <div>
                {testResult.error ? <div>{testResult.error}</div> : null}
                {testResult.suggestion ? <div style={{ marginTop: 4 }}>建议：{testResult.suggestion}</div> : null}
                <div style={{ marginTop: 4 }}>
                  结论分类：<Tag color={meta.color}>{testResult.category || 'unknown'}</Tag>
                </div>
              </div>
            )}
          />
        ) : null}
      </div>
    );
  };

  renderHistory = () => {
    const { history, historyLoading, historyLoaded } = this.state;
    const columns = [
      { title: '时间', dataIndex: 'time', key: 'time', width: 170 },
      { title: '操作者', dataIndex: 'operator', key: 'operator', width: 120 },
      {
        title: '动作',
        dataIndex: 'action',
        key: 'action',
        width: 140,
        render: text => <Tag color="blue">{ACTION_LABEL[text] || text}</Tag>,
      },
      {
        title: '变更内容',
        dataIndex: 'changes',
        key: 'changes',
        render: items => (
          <Space direction="vertical" size={2}>
            {(items || []).map(item => (
              <span key={item.key}>
                {item.label || item.key}：
                <span className="tpg-mono">{item.oldValue || '（空）'}</span>
                {' → '}
                <span className="tpg-mono">{item.newValue || '（空）'}</span>
              </span>
            ))}
          </Space>
        ),
      },
    ];
    return (
      <div className="tpg-surface">
        <div style={{ marginBottom: 12 }}>
          <Space>
            <Button icon={<ReloadOutlined />} onClick={this.loadHistory} loading={historyLoading}>
              刷新历史
            </Button>
            <span style={{ color: 'var(--tpg-text-muted)' }}>密钥只记录「已更换」，不记录具体值；最多保留 100 条。</span>
          </Space>
        </div>
        <DataState
          loading={historyLoading && !historyLoaded}
          error={null}
          empty={historyLoaded && history.length === 0}
          emptyText="还没有配置变更记录"
        >
          <Table
            rowKey={(record, index) => `${record.time}-${index}`}
            size="small"
            columns={columns}
            dataSource={history}
            pagination={{ pageSize: 10 }}
          />
        </DataState>
      </div>
    );
  };

  render() {
    const { loading, error, activeTab, view } = this.state;
    if (loading && !view) {
      return <DataState loading error={null} empty={false} minHeight={320}><span /></DataState>;
    }
    if (error && !view) {
      return <DataState loading={false} error={error} empty={false} onRetry={this.loadView} minHeight={320}><span /></DataState>;
    }
    const items = [
      { key: 'params', label: '全部参数', children: this.renderParams() },
      { key: 'prompt', label: '提示词', children: this.renderPrompt() },
      { key: 'test', label: '连接验证', children: this.renderTest() },
      { key: 'history', label: '变更历史', children: this.renderHistory() },
    ];
    return (
      <div>
        {this.renderStatus()}
        <Tabs activeKey={activeTab} onChange={this.handleTabChange} items={items} />
      </div>
    );
  }
}

export default AiConfigPanel;
