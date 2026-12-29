<script setup lang="ts">
import { computed } from 'vue'
import { generateQrMatrix } from '@/utils/qrcode'

const props = withDefaults(
  defineProps<{
    value: string
    size?: number
    margin?: number
  }>(),
  {
    size: 180,
    margin: 4
  }
)

const qrData = computed(() => {
  const text = (props.value || '').trim()
  if (!text) {
    return null
  }
  try {
    const matrix = generateQrMatrix(text)
    const count = matrix.length
    const total = count + props.margin * 2
    const paths: string[] = []
    for (let r = 0; r < count; r++) {
      for (let c = 0; c < count; c++) {
        if (matrix[r][c]) {
          paths.push(`M${c + props.margin},${r + props.margin}h1v1h-1z`)
        }
      }
    }
    return {
      viewBox: `0 0 ${total} ${total}`,
      path: paths.join('')
    }
  } catch {
    return null
  }
})
</script>

<template>
  <div
    class="qr-svg-wrap"
    :style="{ width: `${size}px`, height: `${size}px` }"
  >
    <svg
      v-if="qrData"
      :viewBox="qrData.viewBox"
      :width="size"
      :height="size"
      shape-rendering="crispEdges"
      role="img"
      aria-label="Google 2FA 二维码"
    >
      <rect width="100%" height="100%" fill="#ffffff" />
      <path :d="qrData.path" fill="#0f172a" />
    </svg>
    <div v-else class="qr-empty">暂无二维码数据</div>
  </div>
</template>

<style scoped>
.qr-svg-wrap {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background-color: #ffffff;
  overflow: hidden;
  padding: 6px;
  box-sizing: border-box;
}

.qr-empty {
  font-size: 12px;
  color: #94a3b8;
  text-align: center;
}
</style>
