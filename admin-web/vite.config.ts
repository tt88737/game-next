import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { resolve } from 'node:path'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': resolve(__dirname, 'src')
    }
  },
  server: {
    port: 3335,
    host: true,
    proxy: {
      '/api/v1': {
        target: 'http://127.0.0.1:8810',
        changeOrigin: true
      }
    }
  },
  build: {
    chunkSizeWarningLimit: 750,
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (id.includes('node_modules')) {
            if (id.includes('@element-plus/icons-vue')) return 'ep-icons'
            if (id.includes('element-plus')) return 'ep-core'
            if (id.includes('vue-router') || id.includes('pinia') || id.includes('/vue/')) return 'vue-vendor'
            if (id.includes('axios') || id.includes('decimal.js') || id.includes('echarts')) return 'utils-vendor'
          }
        }
      }
    }
  }
})
