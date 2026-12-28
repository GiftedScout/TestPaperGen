import React from 'react';
import { Button } from 'antd';
import { ArrowLeftOutlined } from '@ant-design/icons';

/**
 * 页面标题区（任务包 B1）。
 * 与 PageShell 共用同一套视觉结构，供沿用原有页面结构的页面替换 antd PageHeader。
 * 支持 antd PageHeader 的 title / subTitle / extra / onBack 语义。
 */
export default function PageHead(props) {
  const { title, subTitle, subtitle, extra, onBack, backText = '返回' } = props;
  const sub = subTitle || subtitle;
  return (
    <div className="tpg-page-head">
      <div className="tpg-page-head__main">
        {onBack ? (
          <Button type="link" size="small" icon={<ArrowLeftOutlined />} onClick={onBack} style={{ paddingLeft: 0 }}>
            {backText}
          </Button>
        ) : null}
        <h1 className="tpg-page-head__title">{title}</h1>
        {sub ? <div className="tpg-page-head__subtitle">{sub}</div> : null}
      </div>
      {extra ? <div className="tpg-page-head__extra">{extra}</div> : null}
    </div>
  );
}
