<template>
  <van-tag :type="tagMeta.type" plain round class="status-tag">
    {{ tagMeta.label }}
  </van-tag>
</template>

<script setup lang="ts">
import { computed } from 'vue';

const props = withDefaults(
  defineProps<{
    status: number;
    kind?: 'recharge' | 'withdraw';
  }>(),
  {
    kind: 'recharge',
  }
);

const tagMeta = computed(() => {
  if (props.kind === 'withdraw') {
    switch (props.status) {
      case 1:
        return { label: '已通过', type: 'success' as const };
      case 2:
        return { label: '已驳回', type: 'danger' as const };
      case 3:
        return { label: '出款中', type: 'primary' as const };
      case 4:
        return { label: '出款成功', type: 'success' as const };
      case 5:
        return { label: '出款失败', type: 'danger' as const };
      default:
        return { label: '待审核', type: 'warning' as const };
    }
  }

  switch (props.status) {
    case 1:
      return { label: '已入账', type: 'success' as const };
    case 2:
      return { label: '已驳回', type: 'danger' as const };
    case 3:
      return { label: '已关闭', type: 'default' as const };
    case 4:
      return { label: '支付失败', type: 'danger' as const };
    default:
      return { label: '待确认', type: 'warning' as const };
  }
});
</script>

<style scoped>
.status-tag {
  font-size: 11px;
  padding: 2px 8px;
}
</style>
