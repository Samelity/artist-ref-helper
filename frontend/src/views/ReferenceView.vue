<template>
  <section class="view reference-view">
    <aside class="reference-side">
      <ReferenceSidebar />
    </aside>
    <div class="reference-main">
      <div class="reference-main-inner">
        <PageHeader
          title="参考台"
          description="一组一组的临时参考图，与灵感板相互独立；点开任意一组即可恢复上次的图片和平铺布局。"
        >
          <template #actions>
            <n-button size="small" @click="router.push('/library')">
              <template #icon>
                <AppIcon name="gallery" :size="14" />
              </template>
              去图库挑图
            </n-button>
            <n-button
              v-if="store.current"
              type="primary"
              size="small"
              :disabled="!store.current.images.length"
              @click="canvasVisible = true"
            >
              <template #icon>
                <AppIcon name="expand" :size="14" />
              </template>
              进入画布
            </n-button>
          </template>
        </PageHeader>

        <div v-if="store.current" class="surface surface-pad reference-panel">
          <div class="detail-header">
            <div class="title-wrap">
              <h2>{{ store.current.name }}</h2>
              <span class="meta">{{ store.current.imageCount }} 张图片</span>
            </div>
            <div class="header-actions">
              <n-button quaternary size="small" @click="openRename">重命名</n-button>
              <n-button quaternary size="small" @click="requestRemoveCurrent">删除本组</n-button>
            </div>
          </div>

          <p class="hint">
            在「图库浏览」「文搜图 / 图搜图」的结果卡片，或灵感板多选栏中点击参考台按钮，
            图片会一键加入当前参考台；进入画布后可拖动、缩放与自动平铺，布局会自动保存。
          </p>

          <div v-if="store.current.images.length" class="reference-grid">
            <BoardCard
              v-for="(img, i) in store.current.images"
              :key="img.id"
              :image="img"
              :drag-enabled="false"
              remove-title="移出参考台"
              @preview="openPreview(i)"
              @remove="removeImage(img.id)"
            />
          </div>
          <EmptyState
            v-else
            text="暂存列表还是空的：去图库或检索结果里挑几张图，点击参考台按钮加入"
          />
        </div>
        <div v-else class="surface surface-pad">
          <EmptyState :text="emptyText" />
        </div>
      </div>
    </div>

    <ReferenceCanvas
      v-if="canvasVisible && store.current"
      :session="store.current"
      @close="canvasVisible = false"
    />

    <n-modal
      v-model:show="renameVisible"
      preset="card"
      title="重命名参考台"
      :style="{ width: '420px', maxWidth: 'calc(100vw - 32px)' }"
      :bordered="false"
      :closable="!saving"
      :mask-closable="!saving"
    >
      <n-input
        v-model:value="editName"
        placeholder="参考台名称"
        maxlength="60"
        show-count
        :disabled="saving"
        @keydown.enter="saveRename"
      />
      <template #footer>
        <div class="modal-actions">
          <n-button size="small" :disabled="saving" @click="renameVisible = false">取消</n-button>
          <n-button
            type="primary"
            size="small"
            :loading="saving"
            :disabled="!editName.trim()"
            @click="saveRename"
          >
            保存
          </n-button>
        </div>
      </template>
    </n-modal>
  </section>
</template>

<script setup lang="ts">
import { computed, onActivated, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { NButton, NInput, NModal, useDialog, useMessage } from 'naive-ui'
import PageHeader from '@/components/layout/PageHeader.vue'
import ReferenceSidebar from '@/components/reference/ReferenceSidebar.vue'
import ReferenceCanvas from '@/components/reference/ReferenceCanvas.vue'
import BoardCard from '@/components/board/BoardCard.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import AppIcon from '@/components/common/AppIcon.vue'
import { useReferenceStore } from '@/stores/reference'
import { useLightboxStore } from '@/stores/lightbox'
import { imageUrl } from '@/utils/imageUrl'
import { apiErrorMessage } from '@/api/http'

defineOptions({ name: 'ReferenceView' })

const store = useReferenceStore()
const route = useRoute()
const router = useRouter()
const message = useMessage()
const dialog = useDialog()
const lightbox = useLightboxStore()

const canvasVisible = ref(false)
const renameVisible = ref(false)
const editName = ref('')
const saving = ref(false)

const emptyText = computed(() => {
  if (store.detailLoading) return '参考台加载中…'
  if (store.currentId != null) return '参考台加载失败，请重新选择'
  return '在左侧选择一组参考台，或新建一组开始暂存参考图'
})

onMounted(async () => {
  await store.loadSessions(true)
  const routeId = route.params.sessionId ? Number(route.params.sessionId) : null
  const targetId =
    routeId != null && store.sessions.some((s) => s.id === routeId)
      ? routeId
      : store.currentId != null && store.sessions.some((s) => s.id === store.currentId)
        ? store.currentId
        : store.sessions[0]?.id
  if (targetId != null) await store.select(targetId)
})

let firstActivation = true
onActivated(async () => {
  if (firstActivation) {
    firstActivation = false
    return
  }
  await store.loadSessions(true)
  await store.refreshCurrent()
})

watch(
  () => route.params.sessionId,
  (id) => {
    if (id) void store.select(Number(id))
  },
)

watch(
  () => store.currentId,
  (id) => {
    canvasVisible.value = false
    if (id == null) {
      if (route.name === 'reference-detail') router.replace('/reference')
    } else if (route.params.sessionId !== String(id)) {
      router.replace(`/reference/${id}`)
    }
  },
)

function openPreview(index: number) {
  const session = store.current
  if (!session?.images.length) return
  lightbox.show(
    session.images.map((img) => ({
      src: imageUrl(img.filePath),
      title: img.fileName || '(无文件名)',
    })),
    index,
  )
}

function openRename() {
  if (!store.current) return
  editName.value = store.current.name
  renameVisible.value = true
}

async function saveRename() {
  const session = store.current
  const name = editName.value.trim()
  if (!session || !name || saving.value) return
  saving.value = true
  try {
    await store.rename(session.id, name)
    renameVisible.value = false
    message.success('参考台已重命名')
  } catch (e: unknown) {
    message.error('重命名失败：' + apiErrorMessage(e))
  } finally {
    saving.value = false
  }
}

function requestRemoveCurrent() {
  const session = store.current
  if (!session) return
  dialog.warning({
    title: '删除参考台',
    content: `确定要删除「${session.name}」吗？只删除这组暂存与布局，图片和灵感板不会受影响。`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await store.remove(session.id)
        message.success('参考台已删除')
        router.replace('/reference')
      } catch (e: unknown) {
        message.error('删除失败：' + apiErrorMessage(e))
      }
    },
  })
}

async function removeImage(imageId: number) {
  try {
    await store.removeImages([imageId])
    message.success('已移出参考台')
  } catch (e: unknown) {
    message.error('移出失败：' + apiErrorMessage(e))
  }
}
</script>

<style scoped>
.reference-view {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  align-items: start;
  gap: 0;
  min-height: 100vh;
  min-height: 100dvh;
}

.reference-side {
  position: sticky;
  top: 0;
  height: 100vh;
  height: 100dvh;
  padding: 20px 16px;
  overflow: hidden;
  background: var(--bg-subtle);
  border-right: 1px solid var(--border);
}

.reference-main {
  min-width: 0;
  padding: 32px 36px 64px;
}

.reference-main-inner {
  display: flex;
  flex-direction: column;
  gap: var(--gap-lg);
  max-width: var(--content-max);
  margin: 0 auto;
}

.reference-panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-height: 100%;
}

.detail-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.title-wrap {
  display: flex;
  align-items: baseline;
  gap: 10px;
  min-width: 0;
}

h2 {
  font-size: 17px;
  font-weight: 650;
  letter-spacing: -0.01em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.meta {
  font-size: 12px;
  color: var(--text-4);
  font-variant-numeric: tabular-nums;
  flex: none;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}

.hint {
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--text-3);
  margin-top: -4px;
}

.reference-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(210px, 1fr));
  gap: 18px;
}

.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

@media (max-width: 960px) {
  .reference-main {
    padding: 22px 18px 48px;
  }
}

@media (max-width: 900px) {
  .reference-view {
    display: block;
    min-height: 0;
  }

  .reference-side {
    position: static;
    height: auto;
    padding: 18px 16px;
    border-right: none;
    border-bottom: 1px solid var(--border);
  }

  .reference-main {
    padding: 20px 18px 48px;
  }
}
</style>
