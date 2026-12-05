import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import * as referenceApi from '@/api/reference'
import type {
  ReferenceBatchAddResult,
  ReferenceLayoutItem,
  ReferenceSession,
  ReferenceSessionSummary,
} from '@/types/reference'

const CURRENT_KEY = 'artist-ref-helper:reference-session'

function readCurrentId(): number | null {
  try {
    const raw = localStorage.getItem(CURRENT_KEY)
    const id = raw ? Number(raw) : NaN
    return Number.isFinite(id) && id > 0 ? id : null
  } catch {
    return null
  }
}

export const useReferenceStore = defineStore('reference', () => {
  const sessions = ref<ReferenceSessionSummary[]>([])
  const currentId = ref<number | null>(readCurrentId())
  const current = ref<ReferenceSession | null>(null)
  const listLoading = ref(false)
  const detailLoading = ref(false)

  let listLoaded = false
  let detailSeq = 0
  let loadingId: number | null = null

  const currentSummary = computed(
    () => sessions.value.find((s) => s.id === currentId.value) ?? null,
  )

  function setCurrentId(id: number | null) {
    currentId.value = id
    try {
      if (id == null) localStorage.removeItem(CURRENT_KEY)
      else localStorage.setItem(CURRENT_KEY, String(id))
    } catch {
      // 隐私模式下 localStorage 不可用时仅保留内存状态
    }
  }

  function summaryOf(session: ReferenceSession): ReferenceSessionSummary {
    return {
      id: session.id,
      name: session.name,
      createdAt: session.createdAt,
      updatedAt: session.updatedAt,
      imageCount: session.imageCount,
    }
  }

  function sortSessions() {
    sessions.value.sort((a, b) => {
      const byTime = (b.updatedAt ?? '').localeCompare(a.updatedAt ?? '')
      return byTime !== 0 ? byTime : b.id - a.id
    })
  }

  function syncSummary(summary: ReferenceSessionSummary) {
    const idx = sessions.value.findIndex((s) => s.id === summary.id)
    if (idx >= 0) sessions.value[idx] = summary
    else sessions.value.push(summary)
    sortSessions()
    if (current.value?.id === summary.id) {
      current.value.name = summary.name
      current.value.createdAt = summary.createdAt
      current.value.updatedAt = summary.updatedAt
      current.value.imageCount = summary.imageCount
    }
  }

  async function loadSessions(force = false) {
    if (listLoaded && !force) return sessions.value
    listLoading.value = true
    try {
      sessions.value = await referenceApi.listReferenceSessions()
      listLoaded = true
      if (currentId.value != null && !sessions.value.some((s) => s.id === currentId.value)) {
        setCurrentId(null)
        current.value = null
      }
      sortSessions()
      return sessions.value
    } finally {
      listLoading.value = false
    }
  }

  async function select(id: number | null, force = false) {
    if (id == null) {
      detailSeq++
      setCurrentId(null)
      current.value = null
      detailLoading.value = false
      return
    }
    setCurrentId(id)
    if (!force && current.value?.id === id && loadingId === null) return
    if (!force && loadingId === id) return
    if (current.value?.id !== id) current.value = null
    detailLoading.value = true
    const seq = ++detailSeq
    loadingId = id
    try {
      const detail = await referenceApi.getReferenceSession(id)
      if (seq !== detailSeq || currentId.value !== id) return
      current.value = detail
      syncSummary(summaryOf(detail))
    } catch {
      if (seq === detailSeq) current.value = null
    } finally {
      if (seq === detailSeq) {
        detailLoading.value = false
        loadingId = null
      }
    }
  }

  async function refreshCurrent() {
    if (currentId.value == null) return
    await select(currentId.value, true)
  }

  async function create(name?: string) {
    const created = await referenceApi.createReferenceSession(name?.trim() || undefined)
    sessions.value.push(created)
    sortSessions()
    await select(created.id, true)
    return created
  }

  /** 一键加入前调用：确保存在当前参考台，没有则新建一组。 */
  async function ensureCurrent(): Promise<ReferenceSessionSummary> {
    await loadSessions()
    const existing =
      (currentId.value != null
        ? sessions.value.find((s) => s.id === currentId.value)
        : undefined) ?? sessions.value[0]

    if (existing) {
      setCurrentId(existing.id)
      return existing
    }

    const created = await referenceApi.createReferenceSession()
    sessions.value.push(created)
    sortSessions()
    setCurrentId(created.id)
    return created
  }

  async function addImages(imageIds: number[]): Promise<ReferenceBatchAddResult> {
    const session = await ensureCurrent()
    const result = await referenceApi.addImagesToReference(session.id, imageIds)
    syncSummary(result.session)
    if (current.value?.id === session.id) await refreshCurrent()
    return result
  }

  async function removeImages(imageIds: number[]) {
    if (currentId.value == null) throw new Error('当前没有参考台')
    const sessionId = currentId.value
    const result = await referenceApi.removeImagesFromReference(sessionId, imageIds)
    syncSummary(result.session)
    if (current.value?.id === sessionId) {
      const removed = new Set(imageIds)
      current.value.images = current.value.images.filter((img) => !removed.has(img.id))
    }
    return result
  }

  async function rename(id: number, name: string) {
    const summary = await referenceApi.renameReferenceSession(id, name)
    syncSummary(summary)
    if (current.value?.id === id) current.value.name = summary.name
    return summary
  }

  async function remove(id: number) {
    await referenceApi.deleteReferenceSession(id)
    sessions.value = sessions.value.filter((s) => s.id !== id)
    if (currentId.value === id) {
      detailSeq++
      setCurrentId(null)
      current.value = null
      detailLoading.value = false
    }
  }

  async function saveLayout(items: ReferenceLayoutItem[]) {
    if (currentId.value == null) return
    const summary = await referenceApi.saveReferenceLayout(currentId.value, items)
    syncSummary(summary)
  }

  /** 画布保存布局后同步内存中的详情，避免同页重开画布时按旧布局重排。 */
  function applyLayout(items: ReferenceLayoutItem[]) {
    if (!current.value) return
    const byId = new Map(items.map((item) => [item.imageId, item]))
    for (const img of current.value.images) {
      const layout = byId.get(img.id)
      if (!layout) continue
      img.x = layout.x
      img.y = layout.y
      img.width = layout.width
      img.height = layout.height
      img.zIndex = layout.zIndex
      img.scale = layout.scale
      img.offsetX = layout.offsetX
      img.offsetY = layout.offsetY
    }
  }

  return {
    sessions,
    currentId,
    current,
    listLoading,
    detailLoading,
    currentSummary,
    loadSessions,
    select,
    refreshCurrent,
    create,
    ensureCurrent,
    addImages,
    removeImages,
    rename,
    remove,
    saveLayout,
    applyLayout,
  }
})
