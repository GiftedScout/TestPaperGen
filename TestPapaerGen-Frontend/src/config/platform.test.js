import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { DataTable, DataPanel, PageContainer } from '../components/platform';
import { resolveApiBase } from './requestConfig';
import { request, subscribeRequests, clearRequestErrors } from './request';
import { request as transport } from 'umi';
jest.mock('umi', () => ({request: jest.fn()}));
jest.mock('antd', () => ({
  Table: props => <table><tbody><tr><td>{props.locale.emptyText}</td></tr></tbody></table>,
  Alert: props => <div>{props.message}{props.description}</div>,
  Button: props => <button>{props.children}</button>,
  Skeleton: () => <div>loading</div>
}));
jest.mock('@ant-design/icons', () => ({InboxOutlined: () => <span />}));
test('same-origin and deployment override; reject unsafe URLs', () => {
  expect(resolveApiBase()).toBe(''); expect(resolveApiBase('/api/')).toBe('/api');
  expect(resolveApiBase('https://school.example/')).toBe('https://school.example');
  for (const value of ['//school.example', 'javascript:alert(1)', 'https://user:pass@school.example', 'https://school.example?token=x']) expect(() => resolveApiBase(value)).toThrow();
});
test('table delegates to Antd instead of recursing and renders custom empty state', () => {
  expect(renderToStaticMarkup(<DataTable dataSource={[]} />)).toContain('还没有内容');
});
test('shared loading, empty, error and page title', () => {
  expect(renderToStaticMarkup(<DataPanel loading />)).toContain('loading');
  expect(renderToStaticMarkup(<DataPanel empty />)).toContain('还没有内容');
  expect(renderToStaticMarkup(<DataPanel error="offline" />)).toContain('offline');
  expect(renderToStaticMarkup(<PageContainer title="题库" />)).toContain('<h1>题库</h1>');
});
test('request state returns to idle after failures and clears on retry', async () => {
  clearRequestErrors(); const states=[]; const unsubscribe=subscribeRequests(s => states.push(s));
  transport.mockRejectedValueOnce({response:{status:403}});
  await expect(request('/aiAnalysis/config')).rejects.toBeTruthy();
  expect(states[states.length-1].pending).toBe(0);
  expect(states[states.length-1].errors['/aiAnalysis/config']).toContain('权限');
  transport.mockResolvedValueOnce({code:200,data:{}}); await request('/aiAnalysis/config');
  expect(states[states.length-1].errors).toEqual({}); unsubscribe();
});
