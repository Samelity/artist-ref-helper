<template>
  <Teleport to="body">
    <div
      ref="rootRef"
      class="ref-canvas"
      :class="{ 'lb-open': lightbox.visible }"
      role="dialog"
      aria-modal="true"
      aria-label="参考台画布"
    >
      <div class="canvas-stage">
        <div
          v-for="item in items"
          :key="item.id"
          class="win"
          :class="{
            'is-active': activeId === item.id,
            'is-dragging': draggingId === item.id,
            'is-resizing': resizingId === item.id,
            'is-panning': panningId === item.id,
          }"
          :style="{
            left: item.x + 'px',
            top: item.y + 'px',
            width: item.width + 'px',
            height: item.height + 'px',
            zIndex: item.z,
          }"
          @pointerdown="onWinPointerDown($event, item)"
          @pointermove="onWinPointerMove"
          @pointerup="onWinPointerUp"
          @pointercancel="onWinPointerUp"
          @lostpointercapture="onWinPointerUp"
          @wheel.prevent="onWinWheel($event, item)"
          @dblclick.stop="onDblClick(item)"
        >
          <AsyncImage
            :style="mediaStyle(item)"
            :src="imageUrl(item.filePath)"
            :alt="item.fileName || ''"
            fit="contain"
            :lazy="false"
            dark
            @load="onImageLoad($event, item)"
          />

          <div class="win-bar">
            <span class="win-name" :title="item.fileName || ''">
              {{ item.fileName || '(无文件名)' }}
            </span>
            <span class="win-actions">
              <button
                type="button"
                title="查看大图"
                aria-label="查看大图"
                @pointerdown.stop
                @click.stop="onDblClick(item)"
                @dblclick.stop
              >
                <AppIcon name="expand" :size="13" />
              </button>
              <button
                type="button"
                title="移出参考台"
                aria-label="移出参考台"
                @pointerdown.stop
                @click.stop="removeItem(item.id)"
                @dblclick.stop
              >
                <AppIcon name="close" :size="13" />
              </button>
            </span>
          </div>

          <button
            v-if="Math.abs(item.scale - 1) > 0.001"
            type="button"
            class="win-zoom"
            title="点击恢复 100%"
            @pointerdown.stop
            @click.stop="resetZoom(item)"
            @dblclick.stop
          >
            {{ Math.round(item.scale * 100) }}%
          </button>

          <span
            v-for="dir in RESIZE_DIRECTIONS"
            :key="dir"
            class="win-resize"
            :class="`rz-${dir}`"
            @pointerdown.stop="onResizePointerDown($event, item, dir)"
            @pointermove="onResizePointerMove"
            @pointerup="onResizePointerUp"
            @pointercancel="onResizePointerUp"
            @lostpointercapture="onResizePointerUp"
          />
        </div>
      </div>

      <div class="canvas-toolbar">
        <div class="tb-title">
          <AppIcon name="reference" :size="15" />
          <span class="tb-name" :title="session.name">{{ session.name }}</span>
          <span class="tb-count">{{ items.length }} 张</span>
        </div>
        <div class="tb-actions">
          <button type="button" title="自动平铺" @click="autoTile">
            <AppIcon name="grid" :size="14" />
            平铺
          </button>
          <button type="button" title="切换全屏" @click="toggleFullscreen">
            <AppIcon name="expand" :size="14" />
            {{ isFullscreen ? '退出全屏' : '全屏' }}
          </button>
          <button type="button" class="tb-close" title="退出画布 (Esc)" @click="close">
            <AppIcon name="close" :size="14" />
            退出
          </button>
        </div>
      </div>

      <p class="canvas-hint">
        滚轮缩放图片 · 放大后拖图片平移 · 拖标题栏移动窗口 · 拖边缘或角调整窗口 · 双击查看大图
      </p>
    </div>
  </Teleport>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import type { CSSProperties } from 'vue'
import { useMessage } from 'naive-ui'
import AppIcon from '@/components/common/AppIcon.vue'
import AsyncImage from '@/components/common/AsyncImage.vue'
import { useReferenceStore } from '@/stores/reference'
import { useLightboxStore } from '@/stores/lightbox'
import { imageUrl } from '@/utils/imageUrl'
import { apiErrorMessage } from '@/api/http'
import type { ReferenceSession } from '@/types/reference'

interface CanvasItem {
  id: number
  fileName: string | null
  filePath: string | null
  x: number
  y: number
  width: number
  height: number
  z: number
  placed: boolean
  scale: number
  offsetX: number
  offsetY: number
  naturalWidth: number
  naturalHeight: number
}

interface Rect {
  x: number
  y: number
  width: number
  height: number
}

interface DragState {
  id: number
  pointerId: number
  startX: number
  startY: number
  originX: number
  originY: number
  moved: boolean
}

interface ResizeState {
  id: number
  pointerId: number
  startX: number
  startY: number
  originX: number
  originY: number
  originWidth: number
  originHeight: number
  direction: ResizeDirection
  moved: boolean
}

interface PanState {
  id: number
  pointerId: number
  startX: number
  startY: number
  originX: number
  originY: number
  moved: boolean
}

type ResizeDirection = 'n' | 'e' | 's' | 'w' | 'ne' | 'nw' | 'se' | 'sw'

const RESIZE_DIRECTIONS: ResizeDirection[] = ['n', 'e', 's', 'w', 'nw', 'ne', 'se', 'sw']

const MIN_WIDTH = 120
const MIN_HEIGHT = 90
const MIN_SCALE = 0.25
const MAX_SCALE = 8
const VIEW_PAD = 16
const VIEW_GAP = 12
const TOOLBAR_TOP = 76

const props = defineProps<{ session: ReferenceSession }>()
const emit = defineEmits<{ close: [] }>()

const store = useReferenceStore()
const lightbox = useLightboxStore()
const message = useMessage()

const rootRef = ref<HTMLElement | null>(null)
const viewport = ref({ w: 0, h: 0 })
const items = ref<CanvasItem[]>([])
const draggingId = ref<number | null>(null)
const resizingId = ref<number | null>(null)
const panningId = ref<number | null>(null)
const activeId = ref<number | null>(null)
const isFullscreen = ref(false)

let zCounter = 0
let initialized = false
let saveTimer: ReturnType<typeof setTimeout> | null = null
let saveChain: Promise<unknown> = Promise.resolve()
let resizeObserver: ResizeObserver | null = null
let dragState: DragState | null = null
let resizeState: ResizeState | null = null
let panState: PanState | null = null
let lastDragEndAt = 0

function clamp(value: number, min: number, max: number) {
  return Math.min(max, Math.max(min, value))
}

function measure() {
  const el = rootRef.value
  viewport.value = {
    w: el?.clientWidth || window.innerWidth,
    h: el?.clientHeight || window.innerHeight,
  }
}

function clampItem(item: CanvasItem, vw: number, vh: number) {
  item.width = Math.min(Math.max(MIN_WIDTH, item.width), vw)
  item.height = Math.min(Math.max(MIN_HEIGHT, item.height), vh)
  item.x = clamp(item.x, 0, Math.max(0, vw - item.width))
  item.y = clamp(item.y, 0, Math.max(0, vh - item.height))
}

/** contain 模式下图片在框内的实际显示尺寸；未加载完成时先按框尺寸估算。 */
function contentSize(item: CanvasItem) {
  if (item.naturalWidth > 0 && item.naturalHeight > 0) {
    const fit = Math.min(item.width / item.naturalWidth, item.height / item.naturalHeight)
    return { width: item.naturalWidth * fit, height: item.naturalHeight * fit }
  }
  return { width: item.width, height: item.height }
}

function clampPan(item: CanvasItem) {
  if (item.scale <= 1) {
    item.offsetX = 0
    item.offsetY = 0
    return
  }
  const content = contentSize(item)
  const maxX = Math.max(0, (content.width * item.scale - item.width) / 2)
  const maxY = Math.max(0, (content.height * item.scale - item.height) / 2)
  item.offsetX = clamp(item.offsetX, -maxX, maxX)
  item.offsetY = clamp(item.offsetY, -maxY, maxY)
}

function mediaStyle(item: CanvasItem): CSSProperties {
  if (Math.abs(item.scale - 1) < 0.001 && Math.abs(item.offsetX) < 0.1 && Math.abs(item.offsetY) < 0.1) {
    return {}
  }
  return {
    transform: `translate3d(${item.offsetX}px, ${item.offsetY}px, 0) scale(${item.scale})`,
    transformOrigin: 'center center',
  }
}

function onImageLoad(
  size: { naturalWidth: number; naturalHeight: number },
  item: CanvasItem,
) {
  item.naturalWidth = size.naturalWidth
  item.naturalHeight = size.naturalHeight
  clampPan(item)
}

function onWinWheel(event: WheelEvent, item: CanvasItem) {
  const el = event.currentTarget as HTMLElement | null
  if (!el) return
  const rect = el.getBoundingClientRect()
  const cx = event.clientX - (rect.left + rect.width / 2)
  const cy = event.clientY - (rect.top + rect.height / 2)
  const delta = event.deltaMode === 1 ? event.deltaY * 16 : event.deltaY
  const factor = clamp(Math.exp(-delta * 0.0015), 0.8, 1.25)
  const next = clamp(item.scale * factor, MIN_SCALE, MAX_SCALE)
  if (Math.abs(next - item.scale) < 0.001) return

  const ratio = next / item.scale
  item.offsetX = cx - (cx - item.offsetX) * ratio
  item.offsetY = cy - (cy - item.offsetY) * ratio
  item.scale = next
  clampPan(item)
  scheduleSave()
}

function resetZoom(item: CanvasItem) {
  item.scale = 1
  item.offsetX = 0
  item.offsetY = 0
  saveNow()
}

function computeSlots(count: number, vw: number, vh: number): Rect[] {
  if (count <= 0 || vw <= 0 || vh <= 0) return []
  const cols = Math.max(1, Math.ceil(Math.sqrt(count)))
  const rows = Math.max(1, Math.ceil(count / cols))
  const width = Math.max(
    MIN_WIDTH,
    (vw - VIEW_PAD * 2 - VIEW_GAP * (cols - 1)) / cols,
  )
  const height = Math.max(
    MIN_HEIGHT,
    (vh - TOOLBAR_TOP - VIEW_PAD - VIEW_GAP * (rows - 1)) / rows,
  )
  const slots: Rect[] = []
  for (let row = 0; row < rows; row++) {
    for (let col = 0; col < cols; col++) {
      slots.push({
        x: VIEW_PAD + col * (width + VIEW_GAP),
        y: TOOLBAR_TOP + row * (height + VIEW_GAP),
        width,
        height,
      })
    }
  }
  return slots
}

function intersects(a: Rect, b: Rect) {
  return (
    a.x < b.x + b.width &&
    a.x + a.width > b.x &&
    a.y < b.y + b.height &&
    a.y + a.height > b.y
  )
}

function placeUnplaced() {
  const vw = viewport.value.w
  const vh = viewport.value.h
  const unplaced = items.value.filter((item) => !item.placed)
  if (!unplaced.length) return

  const placedRects: Rect[] = items.value
    .filter((item) => item.placed)
    .map((item) => ({ x: item.x, y: item.y, width: item.width, height: item.height }))
  const slots = computeSlots(items.value.length, vw, vh)
  let slotIndex = 0
  let fallbackIndex = 0

  for (const item of unplaced) {
    let slot: Rect | null = null
    while (slotIndex < slots.length) {
      const candidate = slots[slotIndex++]
      if (!placedRects.some((rect) => intersects(rect, candidate))) {
        slot = candidate
        break
      }
    }
    if (!slot) {
      const base = slots[0]
      slot = {
        x: clamp(40 + (fallbackIndex % 5) * 32, 0, Math.max(0, vw - base.width)),
        y: clamp(100 + (fallbackIndex % 5) * 32, 0, Math.max(0, vh - base.height)),
        width: base.width,
        height: base.height,
      }
      fallbackIndex++
    }
    item.x = slot.x
    item.y = slot.y
    item.width = slot.width
    item.height = slot.height
    item.placed = true
    placedRects.push(slot)
  }
}

function init() {
  const vw = viewport.value.w
  const vh = viewport.value.h
  const list: CanvasItem[] = props.session.images.map((img, index) => {
    const placed =
      img.x != null &&
      img.y != null &&
      img.width != null &&
      img.height != null &&
      img.width > 0 &&
      img.height > 0
    return {
      id: img.id,
      fileName: img.fileName,
      filePath: img.filePath,
      x: img.x ?? 0,
      y: img.y ?? 0,
      width: img.width ?? 0,
      height: img.height ?? 0,
      z: img.zIndex ?? index + 1,
      placed,
      scale: clamp(img.scale ?? 1, MIN_SCALE, MAX_SCALE),
      offsetX: img.offsetX ?? 0,
      offsetY: img.offsetY ?? 0,
      naturalWidth: 0,
      naturalHeight: 0,
    }
  })
  items.value = list

  for (const item of list) {
    if (item.placed) clampItem(item, vw, vh)
  }
  placeUnplaced()
  for (const item of list) clampPan(item)

  zCounter = list.reduce((max, item) => Math.max(max, item.z), 0)
  activeId.value =
    list.length > 0
      ? list.reduce((top, item) => (item.z > top.z ? item : top), list[0]).id
      : null

  initialized = true
  saveNow()
}

function bringToFront(item: CanvasItem) {
  activeId.value = item.id
  item.z = ++zCounter
  scheduleSave()
}

function onWinPointerDown(event: PointerEvent, item: CanvasItem) {
  if (event.button !== 0) return
  bringToFront(item)
  const target = event.target as HTMLElement
  if (
    target.closest('.win-actions') ||
    target.closest('.win-resize') ||
    target.closest('.win-zoom')
  ) {
    return
  }

  if (item.scale > 1.001 && !target.closest('.win-bar')) {
    panState = {
      id: item.id,
      pointerId: event.pointerId,
      startX: event.clientX,
      startY: event.clientY,
      originX: item.offsetX,
      originY: item.offsetY,
      moved: false,
    }
    panningId.value = item.id
    ;(event.currentTarget as HTMLElement).setPointerCapture(event.pointerId)
    return
  }

  dragState = {
    id: item.id,
    pointerId: event.pointerId,
    startX: event.clientX,
    startY: event.clientY,
    originX: item.x,
    originY: item.y,
    moved: false,
  }
  draggingId.value = item.id
  ;(event.currentTarget as HTMLElement).setPointerCapture(event.pointerId)
}

function onWinPointerMove(event: PointerEvent) {
  if (panState) {
    const item = items.value.find((i) => i.id === panState?.id)
    if (!item) return
    const dx = event.clientX - panState.startX
    const dy = event.clientY - panState.startY
    if (dx * dx + dy * dy > 9) panState.moved = true
    item.offsetX = panState.originX + dx
    item.offsetY = panState.originY + dy
    clampPan(item)
    return
  }
  if (!dragState) return
  const item = items.value.find((i) => i.id === dragState?.id)
  if (!item) return
  const dx = event.clientX - dragState.startX
  const dy = event.clientY - dragState.startY
  if (dx * dx + dy * dy > 9) dragState.moved = true
  item.x = clamp(dragState.originX + dx, 0, Math.max(0, viewport.value.w - item.width))
  item.y = clamp(dragState.originY + dy, 0, Math.max(0, viewport.value.h - item.height))
}

function onWinPointerUp(event: PointerEvent) {
  if (panState) {
    const el = event.currentTarget as HTMLElement | null
    if (el?.hasPointerCapture(panState.pointerId)) {
      el.releasePointerCapture(panState.pointerId)
    }
    const moved = panState.moved
    panState = null
    panningId.value = null
    if (moved) {
      lastDragEndAt = Date.now()
      saveNow()
    }
    return
  }
  if (!dragState) return
  const el = event.currentTarget as HTMLElement | null
  if (el?.hasPointerCapture(dragState.pointerId)) {
    el.releasePointerCapture(dragState.pointerId)
  }
  const moved = dragState.moved
  dragState = null
  draggingId.value = null
  if (moved) {
    lastDragEndAt = Date.now()
    saveNow()
  }
}

function onResizePointerDown(
  event: PointerEvent,
  item: CanvasItem,
  direction: ResizeDirection,
) {
  if (event.button !== 0) return
  event.stopPropagation()
  bringToFront(item)
  resizeState = {
    id: item.id,
    pointerId: event.pointerId,
    startX: event.clientX,
    startY: event.clientY,
    originX: item.x,
    originY: item.y,
    originWidth: item.width,
    originHeight: item.height,
    direction,
    moved: false,
  }
  resizingId.value = item.id
  ;(event.currentTarget as HTMLElement).setPointerCapture(event.pointerId)
}

function onResizePointerMove(event: PointerEvent) {
  if (!resizeState) return
  const item = items.value.find((i) => i.id === resizeState?.id)
  if (!item) return
  const dx = event.clientX - resizeState.startX
  const dy = event.clientY - resizeState.startY
  if (dx * dx + dy * dy > 9) resizeState.moved = true

  const {
    direction,
    originX,
    originY,
    originWidth,
    originHeight,
  } = resizeState
  let left = originX
  let top = originY
  let right = originX + originWidth
  let bottom = originY + originHeight

  if (direction.includes('w')) {
    left = clamp(originX + dx, 0, right - MIN_WIDTH)
  } else if (direction.includes('e')) {
    right = clamp(right + dx, left + MIN_WIDTH, viewport.value.w)
  }
  if (direction.includes('n')) {
    top = clamp(originY + dy, 0, bottom - MIN_HEIGHT)
  } else if (direction.includes('s')) {
    bottom = clamp(bottom + dy, top + MIN_HEIGHT, viewport.value.h)
  }

  item.x = left
  item.y = top
  item.width = right - left
  item.height = bottom - top
  clampPan(item)
}

function onResizePointerUp(event: PointerEvent) {
  if (!resizeState) return
  const el = event.currentTarget as HTMLElement | null
  if (el?.hasPointerCapture(resizeState.pointerId)) {
    el.releasePointerCapture(resizeState.pointerId)
  }
  const moved = resizeState.moved
  resizeState = null
  resizingId.value = null
  if (moved) saveNow()
}

function autoTile() {
  if (!items.value.length) return
  const slots = computeSlots(items.value.length, viewport.value.w, viewport.value.h)
  items.value.forEach((item, index) => {
    const slot = slots[index]
    if (!slot) return
    item.x = slot.x
    item.y = slot.y
    item.width = slot.width
    item.height = slot.height
    item.placed = true
    clampPan(item)
  })
  saveNow()
}

function onDblClick(item: CanvasItem) {
  if (Date.now() - lastDragEndAt < 300) return
  const list = items.value.map((i) => ({
    src: imageUrl(i.filePath),
    title: i.fileName || '(无文件名)',
  }))
  const index = items.value.findIndex((i) => i.id === item.id)
  if (index < 0) return
  lightbox.show(list, index)
}

async function removeItem(imageId: number) {
  try {
    await store.removeImages([imageId])
    items.value = items.value.filter((item) => item.id !== imageId)
    if (!items.value.length) {
      close()
      return
    }
    scheduleSave()
  } catch (e: unknown) {
    message.error('移出失败：' + apiErrorMessage(e))
  }
}

function scheduleSave() {
  if (saveTimer) clearTimeout(saveTimer)
  saveTimer = setTimeout(saveNow, 500)
}

function saveNow() {
  if (saveTimer) {
    clearTimeout(saveTimer)
    saveTimer = null
  }
  // store.saveLayout 写入当前参考台，会话已切换时丢弃旧画布的布局
  if (store.currentId !== props.session.id) return
  const payload = items.value.map((item) => ({
    imageId: item.id,
    x: Math.round(item.x),
    y: Math.round(item.y),
    width: Math.round(item.width),
    height: Math.round(item.height),
    zIndex: item.z,
    scale: Number(item.scale.toFixed(3)),
    offsetX: Math.round(item.offsetX),
    offsetY: Math.round(item.offsetY),
  }))
  if (!payload.length) return
  store.applyLayout(payload)
  saveChain = saveChain
    .then(() => store.saveLayout(payload))
    .catch(() => {
      // 单次保存失败不打断画布操作，下一次拖动会再次回写完整布局
    })
}

function close() {
  saveNow()
  emit('close')
}

function toggleFullscreen() {
  if (document.fullscreenElement) {
    void document.exitFullscreen().catch(() => {})
  } else {
    void rootRef.value?.requestFullscreen().catch(() => {})
  }
}

function onFullscreenChange() {
  isFullscreen.value = Boolean(document.fullscreenElement)
}

function handleViewportResize() {
  if (!initialized) return
  const prevW = viewport.value.w
  const prevH = viewport.value.h
  measure()
  if (prevW === viewport.value.w && prevH === viewport.value.h) return
  for (const item of items.value) {
    clampItem(item, viewport.value.w, viewport.value.h)
    clampPan(item)
  }
  scheduleSave()
}

function onKeydown(event: KeyboardEvent) {
  if (event.key !== 'Escape') return
  // 大图预览打开时 Esc 归预览关闭；原生全屏时 Esc 交给浏览器退出全屏
  if (lightbox.visible || document.fullscreenElement) return
  event.preventDefault()
  event.stopPropagation()
  close()
}

onMounted(async () => {
  window.addEventListener('keydown', onKeydown, true)
  window.addEventListener('fullscreenchange', onFullscreenChange)
  await nextTick()
  measure()
  init()
  resizeObserver = new ResizeObserver(handleViewportResize)
  if (rootRef.value) resizeObserver.observe(rootRef.value)
})

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  window.removeEventListener('keydown', onKeydown, true)
  window.removeEventListener('fullscreenchange', onFullscreenChange)
  if (saveTimer) saveNow()
})
</script>

<style scoped>
.ref-canvas {
  position: fixed;
  inset: 0;
  z-index: 1500;
  overflow: hidden;
  color: #fff;
  user-select: none;
  touch-action: none;
  background:
    radial-gradient(1200px 800px at 50% 0%, #161b2a 0%, #0b0d14 55%, #07080c 100%);
}

/* 全屏时大图预览嵌入画布内部，避免工具栏压在预览之上 */
.ref-canvas.lb-open .canvas-toolbar,
.ref-canvas.lb-open .canvas-hint {
  display: none;
}

.canvas-stage {
  position: absolute;
  inset: 0;
}

.win {
  position: absolute;
  overflow: hidden;
  background: #0f1118;
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 10px;
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.45);
  cursor: grab;
  touch-action: none;
  transition: border-color var(--dur) var(--ease), box-shadow var(--dur) var(--ease);
}

.win.is-active {
  border-color: rgba(255, 255, 255, 0.34);
  box-shadow: 0 18px 44px rgba(0, 0, 0, 0.58);
}

.win.is-dragging {
  cursor: grabbing;
}

.win.is-dragging .win-bar {
  cursor: grabbing;
}

.win.is-panning {
  cursor: grabbing;
}

.win-bar {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 4px 6px 16px;
  background: linear-gradient(rgba(5, 7, 12, 0.78), rgba(5, 7, 12, 0));
  opacity: 0;
  cursor: grab;
  transition: opacity var(--dur) var(--ease);
}

.win:hover .win-bar,
.win.is-active .win-bar {
  opacity: 1;
}

.win-name {
  flex: 1;
  min-width: 0;
  font-size: 11.5px;
  font-weight: 500;
  color: rgba(255, 255, 255, 0.92);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.8);
}

.win-actions {
  position: relative;
  z-index: 5;
  display: flex;
  gap: 2px;
  pointer-events: auto;
}

.win-actions button {
  width: 22px;
  height: 22px;
  display: grid;
  place-items: center;
  padding: 0;
  color: rgba(255, 255, 255, 0.9);
  background: rgba(18, 21, 30, 0.66);
  border: 1px solid rgba(255, 255, 255, 0.18);
  border-radius: 50%;
  cursor: pointer;
  backdrop-filter: blur(6px);
  transition: background var(--dur) var(--ease), border-color var(--dur) var(--ease);
}

.win-actions button:hover {
  background: var(--brand);
  border-color: var(--brand);
}

.win-zoom {
  position: absolute;
  left: 6px;
  bottom: 6px;
  z-index: 5;
  height: 22px;
  min-width: 44px;
  padding: 0 8px;
  font-family: inherit;
  font-size: 11px;
  font-weight: 600;
  color: rgba(255, 255, 255, 0.9);
  background: rgba(18, 21, 30, 0.72);
  border: 1px solid rgba(255, 255, 255, 0.18);
  border-radius: 999px;
  cursor: pointer;
  font-variant-numeric: tabular-nums;
  backdrop-filter: blur(6px);
  transition: background var(--dur) var(--ease), border-color var(--dur) var(--ease);
}

.win-zoom:hover {
  background: var(--brand);
  border-color: var(--brand);
}

.win-resize {
  position: absolute;
  z-index: 3;
  opacity: 0;
  transition: opacity var(--dur) var(--ease);
}

.rz-n,
.rz-s {
  left: 12px;
  right: 12px;
  height: 6px;
  cursor: ns-resize;
}

.rz-n {
  top: 0;
}

.rz-s {
  bottom: 0;
}

.rz-w,
.rz-e {
  top: 12px;
  bottom: 12px;
  width: 6px;
  cursor: ew-resize;
}

.rz-w {
  left: 0;
}

.rz-e {
  right: 0;
}

.rz-nw,
.rz-ne,
.rz-sw,
.rz-se {
  z-index: 4;
  width: 14px;
  height: 14px;
}

.rz-nw {
  top: 0;
  left: 0;
  cursor: nwse-resize;
}

.rz-ne {
  top: 0;
  right: 0;
  cursor: nesw-resize;
}

.rz-sw {
  bottom: 0;
  left: 0;
  cursor: nesw-resize;
}

.rz-se {
  right: 0;
  bottom: 0;
  cursor: nwse-resize;
}

.rz-nw::before,
.rz-ne::before,
.rz-sw::before,
.rz-se::before {
  content: '';
  position: absolute;
  width: 8px;
  height: 8px;
  border: 0 solid rgba(255, 255, 255, 0.62);
  filter: drop-shadow(0 1px 2px rgba(0, 0, 0, 0.8));
}

.rz-nw::before {
  top: 3px;
  left: 3px;
  border-top-width: 2px;
  border-left-width: 2px;
  border-radius: 2px 0 0 0;
}

.rz-ne::before {
  top: 3px;
  right: 3px;
  border-top-width: 2px;
  border-right-width: 2px;
  border-radius: 0 2px 0 0;
}

.rz-sw::before {
  bottom: 3px;
  left: 3px;
  border-bottom-width: 2px;
  border-left-width: 2px;
  border-radius: 0 0 0 2px;
}

.rz-se::before {
  right: 3px;
  bottom: 3px;
  border-right-width: 2px;
  border-bottom-width: 2px;
  border-radius: 0 0 2px 0;
}

.rz-n:hover,
.rz-s:hover,
.rz-w:hover,
.rz-e:hover {
  background: rgba(255, 255, 255, 0.16);
}

.win:hover .win-resize,
.win.is-active .win-resize,
.win.is-resizing .win-resize {
  opacity: 1;
}

.canvas-toolbar {
  position: absolute;
  top: 14px;
  left: 50%;
  z-index: 99999;
  transform: translateX(-50%);
  display: flex;
  align-items: center;
  gap: 10px;
  max-width: calc(100vw - 24px);
  padding: 5px 6px 5px 14px;
  background: rgba(18, 21, 30, 0.78);
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 999px;
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.35);
  backdrop-filter: blur(12px);
}

.tb-title {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  color: rgba(255, 255, 255, 0.86);
}

.tb-name {
  max-width: 220px;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.tb-count {
  flex: none;
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.55);
  font-variant-numeric: tabular-nums;
}

.tb-actions {
  display: flex;
  align-items: center;
  gap: 2px;
}

.tb-actions button {
  display: flex;
  align-items: center;
  gap: 5px;
  height: 30px;
  padding: 0 10px;
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 500;
  color: rgba(255, 255, 255, 0.9);
  background: transparent;
  border: none;
  border-radius: 999px;
  cursor: pointer;
  transition: background var(--dur) var(--ease), color var(--dur) var(--ease);
}

.tb-actions button:hover {
  background: rgba(255, 255, 255, 0.14);
  color: #fff;
}

.tb-actions .tb-close:hover {
  background: rgba(220, 38, 38, 0.62);
}

.canvas-hint {
  position: absolute;
  bottom: 12px;
  left: 50%;
  z-index: 99999;
  transform: translateX(-50%);
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.45);
  white-space: nowrap;
  pointer-events: none;
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.8);
}

@media (max-width: 720px) {
  .canvas-toolbar {
    flex-wrap: wrap;
    justify-content: center;
    border-radius: 16px;
    padding: 6px 8px;
  }

  .tb-name {
    max-width: 140px;
  }

  .canvas-hint {
    display: none;
  }
}
</style>
