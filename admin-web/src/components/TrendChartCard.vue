<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

export interface TrendChartSeries {
  name: string
  color?: string
  data: number[]
}

const props = withDefaults(
  defineProps<{
    title: string
    subtitle?: string
    type?: 'line' | 'bar'
    categories: string[]
    series: TrendChartSeries[]
    height?: number
    loading?: boolean
    emptyText?: string
    valueFormatter?: (val: number) => string
  }>(),
  {
    subtitle: '',
    type: 'line',
    height: 280,
    loading: false,
    emptyText: '暂无图表数据',
    valueFormatter: undefined
  }
)

const DEFAULT_COLORS = ['#2563eb', '#10b981', '#f59e0b', '#ef4444', '#8b5cf6', '#06b6d4']

const containerRef = ref<HTMLElement | null>(null)
const containerWidth = ref(800)
const hiddenSeries = ref<Record<string, boolean>>({})
const activeIndex = ref<number | null>(null)

let resizeObserver: ResizeObserver | null = null

onMounted(() => {
  if (!containerRef.value) return
  containerWidth.value = Math.max(containerRef.value.clientWidth || 800, 320)
  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver((entries) => {
      for (const entry of entries) {
        if (entry.contentRect.width > 0) {
          containerWidth.value = Math.max(Math.round(entry.contentRect.width), 320)
        }
      }
    })
    resizeObserver.observe(containerRef.value)
  }
})

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  resizeObserver = null
})

const padding = { top: 20, right: 20, bottom: 38, left: 62 }

const plotWidth = computed(() => Math.max(containerWidth.value - padding.left - padding.right, 100))
const plotHeight = computed(() => Math.max(props.height - padding.top - padding.bottom, 80))

const normalizedSeries = computed(() =>
  props.series.map((s, idx) => ({
    ...s,
    color: s.color || DEFAULT_COLORS[idx % DEFAULT_COLORS.length],
    visible: !hiddenSeries.value[s.name]
  }))
)

const visibleSeries = computed(() => normalizedSeries.value.filter((s) => s.visible))

const hasData = computed(() => props.categories.length > 0 && props.series.length > 0)

function toggleSeries(name: string): void {
  hiddenSeries.value = {
    ...hiddenSeries.value,
    [name]: !hiddenSeries.value[name]
  }
}

const yBounds = computed(() => {
  const vals: number[] = []
  for (const s of visibleSeries.value) {
    for (let i = 0; i < props.categories.length; i++) {
      const v = Number(s.data[i] ?? 0)
      if (!Number.isNaN(v) && Number.isFinite(v)) {
        vals.push(v)
      }
    }
  }
  let minVal = vals.length > 0 ? Math.min(0, ...vals) : 0
  let maxVal = vals.length > 0 ? Math.max(0, ...vals) : 100

  if (minVal === maxVal) {
    maxVal = minVal === 0 ? 100 : minVal + Math.abs(minVal) * 0.2
  } else {
    const span = maxVal - minVal
    if (maxVal > 0) maxVal += span * 0.1
    if (minVal < 0) minVal -= span * 0.1
  }

  return { minVal, maxVal, span: maxVal - minVal || 1 }
})

function valueToY(val: number): number {
  const { minVal, span } = yBounds.value
  const ratio = (val - minVal) / span
  return padding.top + plotHeight.value * (1 - ratio)
}

const yZero = computed(() => valueToY(0))

const yTicks = computed(() => {
  const count = 4
  const { minVal, maxVal } = yBounds.value
  const step = (maxVal - minVal) / count
  const ticks: Array<{ value: number; y: number; label: string }> = []
  for (let i = 0; i <= count; i++) {
    const val = minVal + step * i
    ticks.push({
      value: val,
      y: valueToY(val),
      label: formatAxisNumber(val)
    })
  }
  return ticks
})

function formatAxisNumber(val: number): string {
  const abs = Math.abs(val)
  if (abs >= 100000000) {
    return `${(val / 100000000).toFixed(1).replace(/\.0$/, '')}亿`
  }
  if (abs >= 10000) {
    return `${(val / 10000).toFixed(1).replace(/\.0$/, '')}万`
  }
  if (abs >= 100 || Number.isInteger(val)) {
    return val.toFixed(0)
  }
  return val.toFixed(1)
}

function formatTooltipValue(val: number): string {
  if (props.valueFormatter) return props.valueFormatter(val)
  return val.toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })
}

function slotCenterX(index: number): number {
  const n = props.categories.length
  if (n <= 0) return padding.left
  if (props.type === 'line') {
    if (n === 1) return padding.left + plotWidth.value / 2
    return padding.left + (plotWidth.value * index) / (n - 1)
  }
  const slotW = plotWidth.value / n
  return padding.left + slotW * (index + 0.5)
}

const xStep = computed(() => {
  const n = props.categories.length
  if (n <= 1) return plotWidth.value
  return props.type === 'line' ? plotWidth.value / (n - 1) : plotWidth.value / n
})

const labelSkipInterval = computed(() => {
  const maxLabels = Math.max(Math.floor(plotWidth.value / 72), 2)
  return Math.max(1, Math.ceil(props.categories.length / maxLabels))
})

function shouldShowXLabel(idx: number): boolean {
  const n = props.categories.length
  if (idx === 0 || idx === n - 1) return true
  if (idx % labelSkipInterval.value !== 0) return false
  return slotCenterX(n - 1) - slotCenterX(idx) >= 66
}

function xLabelAnchor(idx: number): 'start' | 'middle' | 'end' {
  if (props.type !== 'line') return 'middle'
  if (idx === 0) return 'start'
  if (idx === props.categories.length - 1) return 'end'
  return 'middle'
}

function truncateLabel(label: string, maxLen = 10): string {
  if (!label) return '-'
  return label.length > maxLen ? `${label.slice(0, maxLen - 1)}…` : label
}

const linePaths = computed(() => {
  if (props.type !== 'line') return []
  return visibleSeries.value.map((s) => {
    const points = props.categories.map((_, idx) => {
      const val = Number(s.data[idx] ?? 0)
      return {
        x: slotCenterX(idx),
        y: valueToY(Number.isNaN(val) ? 0 : val),
        val: Number.isNaN(val) ? 0 : val
      }
    })
    const d = points
      .map((pt, idx) => `${idx === 0 ? 'M' : 'L'} ${pt.x.toFixed(1)} ${pt.y.toFixed(1)}`)
      .join(' ')
    return {
      name: s.name,
      color: s.color,
      d,
      points
    }
  })
})

const barGroups = computed(() => {
  if (props.type !== 'bar') return []
  const n = props.categories.length
  const sCount = Math.max(visibleSeries.value.length, 1)
  const slotW = plotWidth.value / Math.max(n, 1)
  const groupW = Math.min(slotW * 0.72, 64)
  const gap = sCount > 1 ? 4 : 0
  const barW = Math.max((groupW - gap * (sCount - 1)) / sCount, 4)

  return props.categories.map((_, catIdx) => {
    const center = slotCenterX(catIdx)
    const startX = center - (barW * sCount + gap * (sCount - 1)) / 2
    const bars = visibleSeries.value.map((s, sIdx) => {
      const raw = Number(s.data[catIdx] ?? 0)
      const val = Number.isNaN(raw) ? 0 : raw
      const yVal = valueToY(val)
      const y0 = yZero.value
      const y = Math.min(yVal, y0)
      const h = Math.max(Math.abs(y0 - yVal), val === 0 ? 1 : 2)
      return {
        name: s.name,
        color: s.color,
        x: startX + sIdx * (barW + gap),
        y,
        width: barW,
        height: h,
        val
      }
    })
    return { catIdx, bars }
  })
})

const hoverSlots = computed(() => {
  const n = props.categories.length
  if (n === 0) return []
  return props.categories.map((label, idx) => {
    const cx = slotCenterX(idx)
    const w = props.type === 'bar' ? plotWidth.value / n : xStep.value
    const x =
      props.type === 'bar'
        ? padding.left + (plotWidth.value / n) * idx
        : Math.max(padding.left, cx - w / 2)
    const clampedW =
      props.type === 'bar'
        ? w
        : Math.min(padding.left + plotWidth.value - x, idx === 0 || idx === n - 1 ? w / 2 : w)
    return {
      idx,
      label,
      cx,
      x,
      width: Math.max(clampedW, 8)
    }
  })
})

const tooltipStyle = computed(() => {
  if (activeIndex.value === null) return {}
  const cx = slotCenterX(activeIndex.value)
  const flipLeft = cx > containerWidth.value * 0.58
  return {
    top: `${padding.top + 8}px`,
    left: flipLeft ? 'auto' : `${Math.min(cx + 12, containerWidth.value - 200)}px`,
    right: flipLeft ? `${Math.max(containerWidth.value - cx + 12, 12)}px` : 'auto'
  }
})
</script>

<template>
  <div v-loading="loading" class="trend-chart-card">
    <div class="chart-header">
      <div class="chart-title-group">
        <span class="chart-title">{{ title }}</span>
        <span v-if="subtitle" class="chart-subtitle">{{ subtitle }}</span>
      </div>
      <div v-if="hasData" class="chart-legend">
        <button
          v-for="item in normalizedSeries"
          :key="item.name"
          type="button"
          class="legend-item"
          :class="{ 'is-hidden': !item.visible }"
          @click="toggleSeries(item.name)"
        >
          <span class="legend-dot" :style="{ backgroundColor: item.color }" />
          <span class="legend-label">{{ item.name }}</span>
        </button>
      </div>
    </div>

    <div ref="containerRef" class="chart-body" @mouseleave="activeIndex = null">
      <el-empty v-if="!hasData" :description="emptyText" :image-size="64" />
      <template v-else>
        <svg
          :viewBox="`0 0 ${containerWidth} ${height}`"
          width="100%"
          :height="height"
          class="chart-svg"
        >
          <!-- Horizontal gridlines & Y-axis labels -->
          <g class="grid-lines">
            <g v-for="(tick, idx) in yTicks" :key="idx">
              <line
                :x1="padding.left"
                :y1="tick.y"
                :x2="containerWidth - padding.right"
                :y2="tick.y"
                stroke="#e2e8f0"
                stroke-dasharray="3 3"
              />
              <text
                :x="padding.left - 8"
                :y="tick.y + 4"
                text-anchor="end"
                class="axis-text"
              >
                {{ tick.label }}
              </text>
            </g>
            <!-- Zero baseline when negative values exist -->
            <line
              v-if="yBounds.minVal < 0 && yBounds.maxVal > 0"
              :x1="padding.left"
              :y1="yZero"
              :x2="containerWidth - padding.right"
              :y2="yZero"
              stroke="#94a3b8"
              stroke-width="1"
            />
          </g>

          <!-- Active column highlight -->
          <rect
            v-if="activeIndex !== null && type === 'bar' && hoverSlots[activeIndex]"
            :x="hoverSlots[activeIndex].x"
            :y="padding.top"
            :width="hoverSlots[activeIndex].width"
            :height="plotHeight"
            fill="#f1f5f9"
          />
          <line
            v-if="activeIndex !== null && type === 'line'"
            :x1="slotCenterX(activeIndex)"
            :y1="padding.top"
            :x2="slotCenterX(activeIndex)"
            :y2="padding.top + plotHeight"
            stroke="#cbd5e1"
            stroke-width="1"
            stroke-dasharray="4 3"
          />

          <!-- Bar series -->
          <g v-if="type === 'bar'">
            <g v-for="group in barGroups" :key="group.catIdx">
              <rect
                v-for="bar in group.bars"
                :key="bar.name"
                :x="bar.x"
                :y="bar.y"
                :width="bar.width"
                :height="bar.height"
                :fill="bar.color"
                rx="2"
                :opacity="activeIndex === null || activeIndex === group.catIdx ? 0.92 : 0.65"
              />
            </g>
          </g>

          <!-- Line series -->
          <g v-if="type === 'line'">
            <g v-for="line in linePaths" :key="line.name">
              <path
                :d="line.d"
                fill="none"
                :stroke="line.color"
                stroke-width="2.2"
                stroke-linecap="round"
                stroke-linejoin="round"
              />
              <circle
                v-for="(pt, idx) in line.points"
                :key="idx"
                :cx="pt.x"
                :cy="pt.y"
                :r="activeIndex === idx ? 5 : 3"
                :fill="activeIndex === idx ? '#ffffff' : line.color"
                :stroke="line.color"
                :stroke-width="activeIndex === idx ? 2.5 : 1"
              />
            </g>
          </g>

          <!-- X-axis labels -->
          <g class="x-axis">
            <line
              :x1="padding.left"
              :y1="padding.top + plotHeight"
              :x2="containerWidth - padding.right"
              :y2="padding.top + plotHeight"
              stroke="#cbd5e1"
            />
            <template v-for="(label, idx) in categories" :key="idx">
              <text
                v-if="shouldShowXLabel(idx)"
                :x="slotCenterX(idx)"
                :y="padding.top + plotHeight + 18"
                :text-anchor="xLabelAnchor(idx)"
                class="axis-text"
              >
                {{ truncateLabel(label, type === 'bar' ? 9 : 10) }}
              </text>
            </template>
          </g>

          <!-- Invisible hover targets -->
          <g>
            <rect
              v-for="slot in hoverSlots"
              :key="slot.idx"
              :x="slot.x"
              :y="padding.top"
              :width="slot.width"
              :height="plotHeight"
              fill="transparent"
              style="cursor: crosshair"
              @mouseenter="activeIndex = slot.idx"
              @mousemove="activeIndex = slot.idx"
            />
          </g>
        </svg>

        <!-- Hover Tooltip -->
        <div v-if="activeIndex !== null" class="chart-tooltip" :style="tooltipStyle">
          <div class="tooltip-title">{{ categories[activeIndex] }}</div>
          <div v-for="s in visibleSeries" :key="s.name" class="tooltip-row">
            <span class="tooltip-name">
              <span class="legend-dot" :style="{ backgroundColor: s.color }" />
              {{ s.name }}
            </span>
            <span class="tooltip-val">
              {{ formatTooltipValue(Number(s.data[activeIndex] ?? 0)) }}
            </span>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.trend-chart-card {
  margin-bottom: 16px;
  padding: 14px 16px;
  border-radius: 8px;
  background-color: #ffffff;
  border: 1px solid #e2e8f0;
}

.chart-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.chart-title-group {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.chart-title {
  font-size: 15px;
  font-weight: 600;
  color: #0f172a;
}

.chart-subtitle {
  font-size: 12px;
  color: #64748b;
}

.chart-legend {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 6px;
  border: none;
  border-radius: 4px;
  background: transparent;
  cursor: pointer;
  font-size: 12px;
  color: #334155;
  transition: opacity 0.15s;
}

.legend-item:hover {
  background-color: #f1f5f9;
}

.legend-item.is-hidden {
  opacity: 0.4;
  text-decoration: line-through;
}

.legend-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.chart-body {
  position: relative;
  width: 100%;
  user-select: none;
}

.chart-svg {
  display: block;
  overflow: visible;
}

.axis-text {
  font-size: 11px;
  fill: #64748b;
}

.chart-tooltip {
  position: absolute;
  z-index: 20;
  min-width: 170px;
  padding: 10px 12px;
  border-radius: 6px;
  background: rgba(15, 23, 42, 0.92);
  color: #f8fafc;
  font-size: 12px;
  pointer-events: none;
  box-shadow: 0 6px 18px rgba(15, 23, 42, 0.22);
}

.tooltip-title {
  margin-bottom: 6px;
  padding-bottom: 4px;
  border-bottom: 1px solid rgba(148, 163, 184, 0.25);
  font-weight: 600;
  color: #ffffff;
}

.tooltip-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  line-height: 1.7;
}

.tooltip-name {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #cbd5e1;
}

.tooltip-val {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: #ffffff;
}
</style>
