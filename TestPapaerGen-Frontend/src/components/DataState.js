import React from 'react';
import { Button, Empty, Spin } from 'antd';
import { LoadingOutlined, ReloadOutlined, WarningOutlined } from '@ant-design/icons';

/**
 * 数据三态（任务包 B1）：加载态、空态、错误态。
 * 数据类页面统一使用，避免直接暴露 antd 默认空表格。
 *
 * <DataState loading={loading} error={error} empty={!list.length} onRetry={this.load}>
 *   <Table ... />
 * </DataState>
 */
export default function DataState(props) {
  const {
    loading,
    error,
    empty,
    emptyText = '暂无数据',
    retryText = '重试',
    onRetry,
    children,
    minHeight = 240,
  } = props;

  if (loading) {
    return (
      <div className="tpg-state" style={{ minHeight }}>
        <Spin size="large" indicator={<LoadingOutlined />} />
        <div className="tpg-state__desc">正在加载数据…</div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="tpg-state" style={{ minHeight }}>
        <WarningOutlined className="tpg-state__icon" />
        <div className="tpg-state__title">数据加载失败</div>
        <div className="tpg-state__desc">{String(error)}</div>
        {onRetry ? (
          <Button icon={<ReloadOutlined />} onClick={onRetry}>
            {retryText}
          </Button>
        ) : null}
      </div>
    );
  }

  if (empty) {
    return (
      <div className="tpg-state" style={{ minHeight }}>
        <Empty description={emptyText} />
      </div>
    );
  }

  return children;
}
