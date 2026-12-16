import React from 'react';
import { Alert, Button, Table, Skeleton } from 'antd';
import { InboxOutlined } from '@ant-design/icons';

export function EmptyState({ title = '还没有内容', description = '调整筛选条件，或添加第一条记录。' }) {
  return <div className="empty-state"><InboxOutlined /><h3>{title}</h3><p>{description}</p></div>;
}
export function PageContainer({ title, description, actions, children }) {
  return <section className="page-container"><header className="page-heading"><div><h1>{title}</h1><p>{description}</p></div><div className="page-actions">{actions}</div></header>{children}</section>;
}
export function DataPanel({ loading, error, empty, onRetry, children, title }) {
  return <section className="data-panel" aria-busy={!!loading}>{title && <h2>{title}</h2>}
    {error ? <Alert type="error" showIcon message="数据加载失败" description={error} action={<Button onClick={onRetry}>重试</Button>} /> :
      loading ? <Skeleton active paragraph={{ rows: 5 }} /> : empty ? <EmptyState /> : children}
  </section>;
}
export function DataTable(props) {
  return <div className="table-scroll"><Table {...props} locale={{ emptyText: <EmptyState />, ...props.locale }} /></div>;
}
