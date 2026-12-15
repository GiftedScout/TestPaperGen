import tokens from './tokens.json';
export function installTheme() {
  Object.keys(tokens).forEach(key => document.documentElement.style.setProperty(`--${key}`, tokens[key]));
}
export default tokens;
