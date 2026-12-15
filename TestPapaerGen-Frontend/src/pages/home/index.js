import React from 'react';
import { connect, history } from 'umi';
import { Button } from 'antd';
import { DatabaseOutlined, FileAddOutlined, HistoryOutlined, ArrowRightOutlined } from '@ant-design/icons';
import { PageContainer } from '../../components/platform';
function Home({username}) {
  const cards = [
    {title:'让知识井然有序', text:'维护题库与知识点，生成并校对解析。好试卷，从可靠的题目开始。', path:'/questionBank', action:'管理题库', icon:<DatabaseOutlined />},
    {title:'把教学目标变成试卷', text:'自由选题，或按章节、难度与题型智能组卷。导出时自由选择是否附带解析。', path:'/questionGenerator', action:'开始组卷', icon:<FileAddOutlined />},
    {title:'每次出卷，都可回顾', text:'查看历史记录、分析题型和难度分布，调整后再次导出。', path:'/questionGenHistory', action:'查看记录', icon:<HistoryOutlined />},
  ];
  return <PageContainer title={`你好，${username || '老师'}`} description="把时间留给教学，把繁琐交给工具。">
    <section className="home-hero"><div className="eyebrow">YOUR TEACHING WORKSPACE</div><h2>从一道好题，<br />到一份好试卷。</h2><p>题库管理 · 智能组卷 · 解析辅助</p><Button type="primary" size="large" onClick={() => history.push('/questionGenerator')}>编排一份试卷 <ArrowRightOutlined /></Button></section>
    <div className="home-grid">{cards.map(card => <section className="data-panel home-card" key={card.path}>{card.icon}<h2>{card.title}</h2><p>{card.text}</p><Button onClick={() => history.push(card.path)}>{card.action} <ArrowRightOutlined /></Button></section>)}</div>
  </PageContainer>;
}
export default connect(({loginModel}) => ({username:loginModel.username}))(Home);
