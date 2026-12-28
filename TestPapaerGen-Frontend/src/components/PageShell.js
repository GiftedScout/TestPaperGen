import React from 'react';

/**
 * 页面外壳（任务包 B1）：统一的页面级标题、主操作区与内容容器。
 * 新页面直接使用；旧页面用 PageHead + 布局的 .tpg-page 容器达到同样结构。
 *
 * 用法：
 * <PageShell title="题库管理" subtitle="..." extra={<Button>主操作</Button>}>
 *   <Table ... />
 * </PageShell>
 *
 * surface=false 时不额外包白色容器，适合页面内部已有多个卡片的情况。
 */
export default function PageShell(props) {
  const { title, subtitle, extra, children, surface = true, className = '' } = props;
  return (
    <div className={className}>
      <div className="tpg-page-head">
        <div className="tpg-page-head__main">
          <h1 className="tpg-page-head__title">{title}</h1>
          {subtitle ? <div className="tpg-page-head__subtitle">{subtitle}</div> : null}
        </div>
        {extra ? <div className="tpg-page-head__extra">{extra}</div> : null}
      </div>
      {surface ? <div className="tpg-surface">{children}</div> : children}
    </div>
  );
}
