import React, { useEffect, useState } from 'react';
import { Alert, Button, Collapse, Form, Input, InputNumber, message, Modal, Select, Switch, Tag } from 'antd';
import { DataPanel } from './platform';
import * as api from '../services/requestServices';
const labels = { enabled:'启用真实 AI', provider:'协议提供商', baseUrl:'兼容接口地址', model:'模型名称', apiKey:'API 密钥', timeoutMs:'连接 / 读取超时（毫秒）', maxTokens:'生成 token 上限', temperature:'采样温度', maxAnalysisLength:'解析字符长度上限', promptTemplate:'用户提示词全文', systemPrompt:'系统提示词全文', maxAttempts:'最大尝试次数' };
const limits = { timeoutMs:[100,120000], maxTokens:[1,32768], temperature:[0,2], maxAnalysisLength:[1,100000], maxAttempts:[1,5] };
function unwrap(response) { if (!response || response.code !== 200) throw new Error(response && response.msg || '操作失败'); return response.data; }
export default function AiConfigPanel() {
  const [form] = Form.useForm();
  const [config, setConfig] = useState(null), [loading, setLoading] = useState(true), [error, setError] = useState('');
  const [busy, setBusy] = useState(''), [probe, setProbe] = useState(null), [models, setModels] = useState([]);
  const [questionId,setQuestionId] = useState(null), [preview,setPreview] = useState(null);
  const apply = data => { setConfig(data); form.setFieldsValue({...data, apiKey:''}); };
  const load = async () => { setLoading(true); setError(''); try { apply(unwrap(await api.getAiConfig())); } catch(e) { setError(e.message || '读取配置失败'); } finally { setLoading(false); } };
  useEffect(() => { load(); }, []);
  const action = async (name, operation) => { setBusy(name); try { await operation(); } catch(e) { const field = String(e.message || '').split('：')[0]; if (labels[field]) form.setFields([{name:field,errors:[e.message]}]); message.error(e.message || '操作失败，请检查连接与权限'); } finally { setBusy(''); } };
  const reset = field => Modal.confirm({ title:field ? `恢复「${labels[field] || field}」默认值？` : '恢复全部启动默认值？', content:'会清除对应的持久化覆盖，立即生效；页面中尚未保存的编辑将丢弃。', okText:'恢复默认', cancelText:'取消', onOk:() => action('reset', async () => { apply(unwrap(await api.resetAiConfig(field ? [field] : undefined))); setPreview(null); message.success('已恢复并持久化'); }) });
  const save = async () => { const values = await form.validateFields(); await action('save',async () => {
    apply(unwrap(await api.saveAiConfig(values))); message.success('已加密保存，当前与重启后均生效'); setProbe(null);
  }); };
  const fields = config && config.fields || {};
  return <DataPanel loading={loading} error={error} onRetry={load}>
    {config && <>
      <Alert type="info" showIcon message="保存即生效 · 重启保持" description="密钥仅发送到后端并加密保存，不回显。留空保留原密钥；恢复默认会清除磁盘覆盖并使用启动配置（含环境变量）。" />
      {config.warning && <Alert type="warning" showIcon message={config.warning} />}
      <div className="config-toolbar"><Tag>{config.enabled ? '真实模型' : 'Mock 演示'}</Tag><span>密钥：{config.apiKeyConfigured ? '已配置' : '未配置'}</span></div>
      <Form form={form} layout="vertical" requiredMark={false} onFinish={save}>
        <div className="config-grid">{Object.keys(fields).map(key => {
          const field = fields[key], wide = key.endsWith('Prompt') || key === 'promptTemplate';
          const rules = key === 'apiKey' ? [] : [{ required:true, message:`请填写${labels[key] || key}` }];
          if (key === 'baseUrl') rules.push({validator:(_,value) => { try { const u = new URL(value); if (!['https:','http:'].includes(u.protocol) || u.username || u.password || u.search || u.hash) throw new Error(); return Promise.resolve(); } catch(_) { return Promise.reject(new Error('请输入不含凭据或查询参数的 http/https 地址')); } }});
          return <div key={key} className={wide ? 'config-wide' : ''}><Form.Item name={key} label={labels[key] || key} rules={rules} valuePropName={field.type === 'boolean' ? 'checked' : 'value'}
            extra={<div className="config-meta"><span>来源：{field.source}{field.overrides ? ` · 覆盖 ${field.overrides}` : ''}</span><Button type="link" size="small" disabled={!!busy} onClick={() => reset(key)}>恢复默认</Button></div>}>
            {field.type === 'boolean' ? <Switch /> : field.type === 'secret' ? <Input.Password autoComplete="new-password" placeholder="留空保留现有密钥" /> : field.type === 'number' ? <InputNumber min={(limits[key] || [0])[0]} max={(limits[key] || [0,100000])[1]} precision={key === 'temperature' ? 2 : 0} /> : key === 'provider' ? <Select options={[{value:'openai-compatible',label:'OpenAI 兼容协议'}]} /> : wide ? <Input.TextArea autoSize={{minRows:4,maxRows:12}} /> : <Input />}
          </Form.Item></div>;
        })}</div>
        <div className="config-toolbar"><Button type="primary" htmlType="submit" loading={busy === 'save'} disabled={!!busy}>保存并生效</Button>
          <Button disabled={!!busy} loading={busy === 'test'} onClick={() => action('test',async () => setProbe(unwrap(await api.testAiConnection(form.getFieldsValue()))))}>测试地址、模型与密钥</Button>
          <Button disabled={!!busy} loading={busy === 'models'} onClick={() => action('models',async () => {setModels(unwrap(await api.listAiModels(form.getFieldsValue())));message.success('模型列表已更新');})}>拉取模型</Button>
          <Button danger disabled={!!busy} onClick={() => reset()}>全部恢复默认</Button></div>
      </Form>
      {models.length > 0 && <Form.Item label="从服务返回的模型中选择"><Select showSearch placeholder="选择模型后点击保存" options={models.map(m => ({value:m.id,label:m.id}))} onChange={model => form.setFieldsValue({model})} /></Form.Item>}
      {probe && <Alert type={probe.ok ? 'success' : 'error'} showIcon message={probe.ok ? `连接成功 · ${probe.latencyMs} ms` : '连接验证失败'} description={probe.error || '地址、密钥与模型已通过最小真实调用验证'} />}
      <Collapse><Collapse.Panel header="提示词预览 · 不调用模型、不修改题目" key="preview"><p>可用占位符：{(config.placeholders || []).map(p => `{${p}}`).join('、')}。输入题库中真实题目的 ID。</p>
        <div className="config-toolbar"><InputNumber aria-label="预览题目 ID" min={1} precision={0} value={questionId} onChange={setQuestionId} /><Button disabled={!questionId || !!busy} loading={busy === 'preview'} onClick={() => action('preview',async () => setPreview(unwrap(await api.previewAiPrompt({questionId, promptTemplate:form.getFieldValue('promptTemplate'), systemPrompt:form.getFieldValue('systemPrompt')}))))}>预览最终文本</Button></div>
        {preview && <><h3>System</h3><pre className="config-preview">{preview.system}</pre><h3>User</h3><pre className="config-preview">{preview.user}</pre></>}
      </Collapse.Panel><Collapse.Panel header="变更记录 · 最近 50 次" key="history">
        {(config.history || []).length === 0 ? <p>尚无配置变更。</p> : config.history.map((event,i) => <section key={i} className="data-panel"><h3>{new Date(event.time).toLocaleString()} · {event.actor}</h3>{event.changes.map(change => <div key={change.field}><strong>{labels[change.field] || change.field}</strong><pre className="config-preview">{change.field === 'apiKey' ? '密钥已更换（不记录值）' : `${String(change.old)} → ${String(change.new)}`}</pre></div>)}</section>)}
      </Collapse.Panel></Collapse>
    </>}
  </DataPanel>;
}
