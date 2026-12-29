<script setup lang="ts">
import { ref } from 'vue'
import { Upload } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { uploadCommonImage } from '@/api/common'

withDefaults(
  defineProps<{
    modelValue?: string
    buttonText?: string
    maxSizeMb?: number
    disabled?: boolean
  }>(),
  {
    modelValue: '',
    buttonText: '本地上传',
    maxSizeMb: 5,
    disabled: false
  }
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
  (e: 'uploaded', value: string): void
}>()

const uploading = ref(false)
const fileInputRef = ref<HTMLInputElement | null>(null)

function triggerSelect(): void {
  if (uploading.value) return
  fileInputRef.value?.click()
}

async function handleFileChange(event: Event): Promise<void> {
  const target = event.target as HTMLInputElement
  const file = target.files?.[0]
  target.value = ''
  if (!file) return

  if (!file.type.startsWith('image/')) {
    ElMessage.warning('请选择图片文件（jpg/png/webp/gif 等）')
    return
  }

  const maxBytes = 5 * 1024 * 1024
  if (file.size > maxBytes) {
    ElMessage.warning('图片大小不能超过 5MB')
    return
  }

  uploading.value = true
  try {
    const url = await uploadCommonImage(file)
    emit('update:modelValue', url)
    emit('uploaded', url)
    ElMessage.success('图片上传成功')
  } finally {
    uploading.value = false
  }
}
</script>

<template>
  <div class="inline-flex shrink-0 items-center">
    <input
      ref="fileInputRef"
      type="file"
      accept="image/*"
      class="hidden"
      @change="handleFileChange"
    />
    <el-button
      type="primary"
      plain
      :icon="Upload"
      :loading="uploading"
      :disabled="disabled"
      @click="triggerSelect"
    >
      {{ buttonText }}
    </el-button>
  </div>
</template>
