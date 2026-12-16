// Same-origin by default; deployment may override public/runtime-config.js without rebuilding.
export function resolveApiBase(value = '') {
  const base = String(value).trim().replace(/\/+$/, '');
  if (!base || (base.startsWith('/') && !base.startsWith('//'))) return base;
  const url = new URL(base);
  if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password || url.search || url.hash)
    throw new Error('API 地址配置无效');
  return base;
}
export const API = resolveApiBase((window.__APP_CONFIG__ || {}).apiBaseUrl);
