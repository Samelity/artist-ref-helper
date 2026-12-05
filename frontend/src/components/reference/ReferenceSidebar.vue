<template>
  <div class="reference-sidebar">
    <section class="create">
      <p class="section-label">新建参考台</p>
      <n-input
        v-model:value="name"
        placeholder="名称（可留空）"
        maxlength="60"
        @keydown.enter="create"
      />
      <n-button type="primary" class="full" :loading="creating" :disabled="creating" @click="create">
        新建一组
      </n-button>
    </section>

    <div class="list-head">
      <p class="section-label">历史参考台</p>
      <span class="count">{{ store.sessions.length }}</span>
    </div>

    <div class="session-list">
      <p v-if="!store.sessions.length" class="empty-hint">暂无参考台，先在上方新建一组</p>
      <div
        v-for="session in store.sessions"
        :key="session.id"
        class="session-item"
        :class="{ active: store.currentId === session.id }"
        role="button"
        tabindex="0"
        @click="store.select(session.id)"
        @keydown.enter.prevent="store.select(session.id)"
      >
        <span class="session-name">{{ session.name }}</span>
        <span class="session-meta">
          {{ session.imageCount }} 张 · {{ formatDate(session.updatedAt) }}
        </span>
        <span class="session-actions">
          <button
            type="button"
            title="删除参考台"
            aria-label="删除参考台"
            @click.stop="remove(session)"
          >
            <AppIcon name="trash" :size="14" />
          </button>
        </span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { NInput, NButton, useMessage, useDialog } from 'naive-ui'
import AppIcon from '@/components/common/AppIcon.vue'
import { useReferenceStore } from '@/stores/reference'
import { formatDate } from '@/utils/format'
import type { ReferenceSessionSummary } from '@/types/reference'

const store = useReferenceStore()
const message = useMessage()
const dialog = useDialog()

const name = ref('')
const creating = ref(false)

async function create() {
  if (creating.value) return
  creating.value = true
  try {
    const session = await store.create(name.value.trim() || undefined)
    name.value = ''
    message.success(`参考台「${session.name}」已创建`)
  } catch (e: unknown) {
    const msg = e instanceof Error ? e.message : String(e)
    message.error('创建失败: ' + msg)
  } finally {
    creating.value = false
  }
}

function remove(session: ReferenceSessionSummary) {
  dialog.warning({
    title: '删除参考台',
    content: `确定要删除「${session.name}」吗？只删除这组暂存与布局，图片和灵感板不会受影响。`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await store.remove(session.id)
        message.success('参考台已删除')
      } catch (e: unknown) {
        const msg = e instanceof Error ? e.message : String(e)
        message.error('删除失败: ' + msg)
      }
    },
  })
}
</script>

<style scoped>
.reference-sidebar {
  display: flex;
  flex-direction: column;
  gap: 8px;
  height: 100%;
  min-height: 0;
}

.create {
  display: flex;
  flex-direction: column;
  flex: none;
  gap: 8px;
}

.section-label {
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 0.05em;
  color: var(--text-4);
}

.full {
  width: 100%;
}

.list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex: none;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid var(--border);
}

.count {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text-3);
  background: var(--bg-hover);
  border-radius: var(--radius-full);
  padding: 1px 8px;
  font-variant-numeric: tabular-nums;
}

.session-list {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  gap: 6px;
  margin-top: 4px;
  padding-right: 2px;
  overflow-y: auto;
}

.empty-hint {
  padding: 14px 10px;
  font-size: 12.5px;
  color: var(--text-4);
  text-align: center;
  border: 1px dashed var(--border);
  border-radius: var(--radius-sm);
}

.session-item {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 12px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition: background var(--dur) var(--ease), border-color var(--dur) var(--ease);
}

.session-item:hover {
  background: var(--bg-hover);
}

.session-item:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: -2px;
}

.session-item.active {
  background: var(--brand-soft);
  border-color: rgba(79, 70, 229, 0.22);
}

.session-name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text-1);
  padding-right: 28px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.session-item.active .session-name {
  color: var(--brand-pressed);
}

.session-meta {
  font-size: 11px;
  color: var(--text-4);
  font-variant-numeric: tabular-nums;
}

.session-actions {
  position: absolute;
  top: 8px;
  right: 8px;
  display: flex;
  gap: 2px;
  opacity: 0;
  transition: opacity var(--dur) var(--ease);
}

.session-item:hover .session-actions,
.session-item:focus-within .session-actions {
  opacity: 1;
}

.session-actions button {
  width: 24px;
  height: 24px;
  display: grid;
  place-items: center;
  padding: 0;
  color: var(--text-4);
  background: transparent;
  border: none;
  border-radius: var(--radius-xs);
  cursor: pointer;
  transition: color var(--dur) var(--ease), background var(--dur) var(--ease);
}

.session-actions button:hover {
  color: var(--danger);
  background: var(--danger-soft);
}

@media (hover: none) {
  .session-actions {
    opacity: 1;
  }
}

@media (max-width: 900px) {
  .reference-sidebar {
    height: auto;
  }

  .session-list {
    flex: none;
    overflow: visible;
  }
}
</style>
