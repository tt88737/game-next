import type { Directive, DirectiveBinding } from 'vue'
import { useAuthStore } from '@/stores/auth'

type PermValue = string | string[] | undefined

function checkPermission(el: HTMLElement, binding: DirectiveBinding<PermValue>): void {
  const { value } = binding
  if (!value || (Array.isArray(value) && value.length === 0)) {
    return
  }
  const authStore = useAuthStore()
  if (!authStore.hasPermission(value)) {
    el.parentNode?.removeChild(el)
  }
}

export const permDirective: Directive<HTMLElement, PermValue> = {
  mounted(el, binding) {
    checkPermission(el, binding)
  },
  updated(el, binding) {
    checkPermission(el, binding)
  }
}
