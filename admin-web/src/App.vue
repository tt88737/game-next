<script setup lang="ts">
import { onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElConfigProvider, ElMessage } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { useAuthStore } from '@/stores/auth'
import { useAppStore } from '@/stores/app'
import { usePendingTodosStore } from '@/stores/pendingTodos'

const router = useRouter()
const authStore = useAuthStore()
const pendingTodosStore = usePendingTodosStore()
useAppStore()

function handleUnauthorized(): void {
  pendingTodosStore.stopPolling(true)
  authStore.logout()
  if (router.currentRoute.value.path !== '/login') {
    ElMessage.warning('登录会话已失效，请重新登录')
    void router.replace({
      path: '/login',
      query: { redirect: router.currentRoute.value.fullPath }
    })
  }
}

function handleHttpError(event: Event): void {
  const customEvent = event as CustomEvent<{ message?: string }>
  const msg = customEvent.detail?.message
  if (msg) {
    ElMessage.error(msg)
  }
}

onMounted(() => {
  window.addEventListener('admin:unauthorized', handleUnauthorized)
  window.addEventListener('admin:http-error', handleHttpError)
})

onUnmounted(() => {
  window.removeEventListener('admin:unauthorized', handleUnauthorized)
  window.removeEventListener('admin:http-error', handleHttpError)
})
</script>

<template>
  <el-config-provider :locale="zhCn">
    <router-view />
  </el-config-provider>
</template>
