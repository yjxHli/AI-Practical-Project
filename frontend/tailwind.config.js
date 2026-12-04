/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{vue,ts}'],
  // 关闭 preflight：逐页重构期间不重置既有页面样式，仅使用工具类还原原型布局。
  corePlugins: {
    preflight: false
  }
}
