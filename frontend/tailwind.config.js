/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{vue,ts}'],
  // 开启 preflight：原型 prototype.html 使用完整 Tailwind 预置样式，
  // 只有保持一致才能逐页 1:1 还原（输入框无内边框、标题无默认边距、边框基线统一）。
  corePlugins: {
    preflight: true
  }
}
