/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{vue,js,ts,jsx,tsx}'],
  corePlugins: {
    // 禁用 preflight 以免重置 Vant 4 既有组件基础样式
    preflight: false,
  },
  theme: {
    extend: {
      colors: {
        gold: {
          primary: '#d4af37',
          light: '#f4dc8f',
          dark: '#9c7a1c',
        },
        obsidian: {
          canvas: '#07080b',
          shell: '#0d0f14',
          card: '#151821',
          elevated: '#1c202c',
        },
      },
    },
  },
  plugins: [],
};
