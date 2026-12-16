import { request as umiRequest } from 'umi';

const listeners = new Set();
let pending = 0;
let errors = {};
const publish = () => listeners.forEach(listener => listener({ pending, errors: { ...errors } }));
export function subscribeRequests(listener) {
  listeners.add(listener); listener({ pending, errors: { ...errors } });
  return () => listeners.delete(listener);
}
export function clearRequestErrors() { errors = {}; publish(); }
export async function request(url, options) {
  const silent = url.endsWith('/getLoginStatus');
  if (!silent) { pending++; publish(); }
  try {
    const result = await umiRequest(url, options);
    if (!silent) {
      if (result && result.code && result.code !== 200) errors[url] = result.msg || '请求失败，请重试';
      else delete errors[url];
    }
    return result;
  } catch (error) {
    if (!silent) errors[url] = error.response && error.response.status === 403 ? '没有访问权限或登录已过期' : '请求失败，请检查连接后重试';
    throw error;
  } finally { if (!silent) { pending--; publish(); } }
}
