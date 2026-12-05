<template>
  <span class="async-image" :class="{ 'is-dark': dark }">
    <span v-if="!loaded" class="ph" aria-hidden="true">
      <span v-if="failed" class="ph-failed">加载失败</span>
      <span v-else class="ph-dots"><i /><i /><i /></span>
    </span>
    <img
      ref="imgRef"
      :src="src"
      :alt="alt"
      :loading="loading"
      :draggable="draggable"
      :style="{ objectFit: fit }"
      :class="{ 'is-loaded': loaded }"
      @load="onLoad"
      @error="onError"
    />
  </span>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'

const props = withDefaults(
  defineProps<{
    src: string
    alt?: string
    fit?: 'cover' | 'contain'
    lazy?: boolean
    draggable?: boolean
    /** 深色画布/预览场景使用暗色占位 */
    dark?: boolean
  }>(),
  { alt: '', fit: 'cover', lazy: true, draggable: false, dark: false },
)

const emit = defineEmits<{
  load: [size: { naturalWidth: number; naturalHeight: number }]
}>()

const imgRef = ref<HTMLImageElement | null>(null)
const loaded = ref(false)
const failed = ref(false)

const loading = computed<'lazy' | 'eager'>(() => (props.lazy ? 'lazy' : 'eager'))

function markLoaded(img: HTMLImageElement) {
  const firstLoad = !loaded.value
  loaded.value = true
  failed.value = false
  if (firstLoad && img.naturalWidth > 0 && img.naturalHeight > 0) {
    emit('load', {
      naturalWidth: img.naturalWidth,
      naturalHeight: img.naturalHeight,
    })
  }
}

function checkCached() {
  const img = imgRef.value
  if (!img || !img.complete) return
  if (img.naturalWidth > 0) {
    markLoaded(img)
  } else if (img.src) {
    failed.value = true
  }
}

function onLoad() {
  const img = imgRef.value
  if (img) markLoaded(img)
}

function onError() {
  failed.value = true
}

watch(
  () => props.src,
  () => {
    loaded.value = false
    failed.value = false
    void nextTick(checkCached)
  },
)

onMounted(checkCached)
</script>

<style scoped>
.async-image {
  position: relative;
  display: block;
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: var(--bg-hover);
}

.async-image.is-dark {
  background: #0d1017;
}

.async-image img {
  position: absolute;
  inset: 0;
  display: block;
  width: 100%;
  height: 100%;
  opacity: 0;
  transition: opacity 0.28s var(--ease), transform 0.35s var(--ease);
}

.async-image img.is-loaded {
  opacity: 1;
}

.ph {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  pointer-events: none;
}

.ph-dots {
  display: flex;
  gap: 5px;
}

.ph-dots i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--text-4);
  animation: async-dots 1.2s ease-in-out infinite;
}

.ph-dots i:nth-child(2) {
  animation-delay: 0.15s;
}

.ph-dots i:nth-child(3) {
  animation-delay: 0.3s;
}

.ph-failed {
  font-size: 12px;
  color: var(--text-4);
}

.is-dark .ph-dots i {
  background: rgba(255, 255, 255, 0.5);
}

.is-dark .ph-failed {
  color: rgba(255, 255, 255, 0.5);
}

@keyframes async-dots {
  0%,
  80%,
  100% {
    opacity: 0.25;
    transform: translateY(0);
  }
  40% {
    opacity: 1;
    transform: translateY(-3px);
  }
}

@media (prefers-reduced-motion: reduce) {
  .async-image img {
    transition: none;
  }

  .ph-dots i {
    animation: none;
    opacity: 0.5;
  }
}
</style>
