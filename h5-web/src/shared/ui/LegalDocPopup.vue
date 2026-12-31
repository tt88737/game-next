<template>
  <van-popup
    :show="show"
    position="bottom"
    round
    closeable
    close-on-popstate
    :style="{ maxHeight: '86vh' }"
    class="legal-doc-popup"
    @update:show="emit('update:show', $event)"
  >
    <div class="legal-popup">
      <div class="legal-popup__head">
        <div class="legal-popup__title gold-text">
          {{ activeDoc?.title || activeDocLabel }}
        </div>
        <div v-if="activeDoc" class="legal-popup__meta">
          <span class="legal-version mono-num">v{{ activeDoc.version }}</span>
          <span v-if="activeDoc.updateTime" class="legal-updated">
            {{ t('compliance.updatedAt', { time: formatDateTimeInSiteTz(activeDoc.updateTime) }) }}
          </span>
        </div>
      </div>

      <van-tabs
        v-if="allowSwitch"
        v-model:active="currentType"
        shrink
        animated
        class="legal-tabs"
        @change="onTabChange"
      >
        <van-tab v-for="tab in docTabs" :key="tab.type" :name="tab.type" :title="tab.label" />
      </van-tabs>

      <div class="legal-popup__body">
        <div v-if="loading" class="legal-loading">
          <van-loading size="22px">{{ t('common.loading') }}</van-loading>
        </div>

        <van-empty
          v-else-if="!activeDoc || blocks.length === 0"
          :description="t('compliance.docEmpty')"
          image-size="56"
        />

        <article v-else class="md-article">
          <template v-for="(block, idx) in blocks" :key="idx">
            <h1 v-if="block.kind === 'heading' && block.level === 1" class="md-h1">
              <template v-for="(tok, ti) in block.tokens" :key="ti">
                <strong v-if="tok.kind === 'strong'">{{ tok.text }}</strong>
                <code v-else-if="tok.kind === 'code'" class="md-code">{{ tok.text }}</code>
                <span v-else>{{ tok.text }}</span>
              </template>
            </h1>
            <h2 v-else-if="block.kind === 'heading' && block.level === 2" class="md-h2">
              <template v-for="(tok, ti) in block.tokens" :key="ti">
                <strong v-if="tok.kind === 'strong'">{{ tok.text }}</strong>
                <code v-else-if="tok.kind === 'code'" class="md-code">{{ tok.text }}</code>
                <span v-else>{{ tok.text }}</span>
              </template>
            </h2>
            <h3 v-else-if="block.kind === 'heading' && block.level === 3" class="md-h3">
              <template v-for="(tok, ti) in block.tokens" :key="ti">
                <strong v-if="tok.kind === 'strong'">{{ tok.text }}</strong>
                <code v-else-if="tok.kind === 'code'" class="md-code">{{ tok.text }}</code>
                <span v-else>{{ tok.text }}</span>
              </template>
            </h3>
            <p v-else-if="block.kind === 'paragraph'" class="md-p">
              <template v-for="(tok, ti) in block.tokens" :key="ti">
                <strong v-if="tok.kind === 'strong'">{{ tok.text }}</strong>
                <code v-else-if="tok.kind === 'code'" class="md-code">{{ tok.text }}</code>
                <span v-else>{{ tok.text }}</span>
              </template>
            </p>
            <ol v-else-if="block.kind === 'list' && block.ordered" class="md-ol">
              <li v-for="(item, li) in block.items" :key="li" class="md-li">
                <template v-for="(tok, ti) in item" :key="ti">
                  <strong v-if="tok.kind === 'strong'">{{ tok.text }}</strong>
                  <code v-else-if="tok.kind === 'code'" class="md-code">{{ tok.text }}</code>
                  <span v-else>{{ tok.text }}</span>
                </template>
              </li>
            </ol>
            <ul v-else-if="block.kind === 'list'" class="md-ul">
              <li v-for="(item, li) in block.items" :key="li" class="md-li">
                <template v-for="(tok, ti) in item" :key="ti">
                  <strong v-if="tok.kind === 'strong'">{{ tok.text }}</strong>
                  <code v-else-if="tok.kind === 'code'" class="md-code">{{ tok.text }}</code>
                  <span v-else>{{ tok.text }}</span>
                </template>
              </li>
            </ul>
          </template>
        </article>
      </div>

      <div class="legal-popup__foot">
        <van-button round block type="primary" @click="emit('update:show', false)">
          {{ t('compliance.closeBtn') }}
        </van-button>
      </div>
    </div>
  </van-popup>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { showToast } from 'vant';
import { complianceApi } from '@/api/compliance';
import type { LegalDocItem, LegalDocType } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { formatDateTimeInSiteTz } from '@/shared/utils/datetime';
import { parseSafeMarkdown } from '@/shared/utils/safeMarkdown';
import { ApiError } from '@/utils/http';

const props = withDefaults(
  defineProps<{
    show: boolean;
    docType?: LegalDocType;
    doc?: LegalDocItem | null;
    allowSwitch?: boolean;
  }>(),
  {
    docType: 'TERMS',
    doc: null,
    allowSwitch: false,
  },
);

const emit = defineEmits<{
  (e: 'update:show', value: boolean): void;
}>();

const { locale, t } = useI18n();
const currentType = ref<LegalDocType>(props.docType);
const docsMap = ref<Partial<Record<LegalDocType, LegalDocItem>>>({});
const loading = ref(false);

const docTabs = computed<Array<{ type: LegalDocType; label: string }>>(() => [
  { type: 'TERMS', label: t('compliance.docTerms') },
  { type: 'PRIVACY', label: t('compliance.docPrivacy') },
  { type: 'RESPONSIBLE_GAMING', label: t('compliance.docResponsibleGaming') },
  { type: 'COOKIE', label: t('compliance.docCookie') },
]);

const activeDocLabel = computed(() => {
  const matched = docTabs.value.find((tab) => tab.type === currentType.value);
  return matched ? matched.label : t('compliance.legalTitle');
});

const activeDoc = computed<LegalDocItem | null>(() => {
  if (props.doc && !props.allowSwitch && props.doc.docType === currentType.value) {
    return props.doc;
  }
  return docsMap.value[currentType.value] ?? (props.doc?.docType === currentType.value ? props.doc : null);
});

const blocks = computed(() => parseSafeMarkdown(activeDoc.value?.contentMd));

async function loadDocs(targetType?: LegalDocType): Promise<void> {
  if (loading.value) return;
  const typeToLoad = targetType ?? currentType.value;
  if (!props.allowSwitch && props.doc && props.doc.docType === typeToLoad && props.doc.contentMd) {
    docsMap.value = { ...docsMap.value, [typeToLoad]: props.doc };
    return;
  }

  loading.value = true;
  try {
    const list = await complianceApi.getLegalDocs({
      locale: locale.value,
      docType: props.allowSwitch ? undefined : typeToLoad,
    });
    const next: Partial<Record<LegalDocType, LegalDocItem>> = { ...docsMap.value };
    for (const item of list) {
      next[item.docType] = item;
    }
    docsMap.value = next;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loading.value = false;
  }
}

function onTabChange(name: string | number): void {
  const nextType = String(name) as LegalDocType;
  currentType.value = nextType;
  if (!docsMap.value[nextType]) {
    void loadDocs(nextType);
  }
}

watch(
  () => [props.show, props.docType, locale.value] as const,
  ([visible, docType, loc], prev) => {
    const localeChanged = prev ? prev[2] !== loc : false;
    if (localeChanged) {
      docsMap.value = {};
    }
    if (visible) {
      currentType.value = docType;
      void loadDocs(docType);
    }
  },
  { immediate: true },
);
</script>

<style scoped>
.legal-popup {
  display: flex;
  flex-direction: column;
  max-height: 86vh;
  padding: 18px 16px calc(18px + var(--safe-bottom));
  background: var(--bg-card);
  color: var(--text-primary);
}

.legal-popup__head {
  padding-right: 28px;
  margin-bottom: 10px;
}

.legal-popup__title {
  font-size: 17px;
  font-weight: 700;
  line-height: 1.35;
}

.legal-popup__meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 6px;
  font-size: 11px;
  color: var(--text-muted);
}

.legal-version {
  display: inline-block;
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--surface-accent-soft);
  border: 1px solid var(--border-gold);
  color: var(--gold-light);
  font-weight: 600;
}

.legal-tabs {
  margin-bottom: 10px;
  border-bottom: 1px solid var(--border-subtle);
}

.legal-popup__body {
  flex: 1;
  min-height: 140px;
  overflow-y: auto;
  padding: 8px 2px 14px;
}

.legal-loading {
  padding: 36px 0;
  display: flex;
  justify-content: center;
}

.md-article {
  display: flex;
  flex-direction: column;
  gap: 10px;
  font-size: 13px;
  line-height: 1.65;
  color: var(--text-secondary);
}

.md-h1 {
  margin: 4px 0 2px;
  font-size: 16px;
  font-weight: 700;
  color: var(--text-primary);
}

.md-h2 {
  margin: 8px 0 2px;
  font-size: 14px;
  font-weight: 700;
  color: var(--gold-light);
}

.md-h3 {
  margin: 6px 0 0;
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary);
}

.md-p {
  margin: 0;
  word-break: break-word;
}

.md-ul,
.md-ol {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.md-li {
  word-break: break-word;
}

.md-article strong {
  color: var(--text-primary);
  font-weight: 700;
}

.md-code {
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  color: var(--gold-light);
  font-family: 'SF Mono', 'Roboto Mono', Consolas, monospace;
  font-size: 12px;
}

.legal-popup__foot {
  padding-top: 10px;
  border-top: 1px solid var(--border-subtle);
}
</style>
