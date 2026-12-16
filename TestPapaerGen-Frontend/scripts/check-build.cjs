const fs = require('fs');
const assert = require('assert');
const css = fs.readFileSync('dist/umi.css', 'utf8');
assert(/\.config-wide\{grid-column:1\s*\/\s*-1/.test(css), 'Less must preserve grid-column slash instead of calculating -1');
const html = fs.readFileSync('dist/index.html', 'utf8');
assert(html.includes('/runtime-config.js'), 'runtime configuration must load');
assert(!html.includes('/static/umi.'), 'assets must use same-origin root paths');
console.log('Production CSS and same-origin asset regression checks passed');

assert(/ant-page-header-heading-extra>\.ant-space\{[^}]*flex-wrap:wrap/.test(css), 'Page action toolbar must wrap on narrow screens');
