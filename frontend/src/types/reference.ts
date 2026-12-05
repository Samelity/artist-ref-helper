import type { ImageItem } from './image'

export interface ReferenceLayout {
  x: number | null
  y: number | null
  width: number | null
  height: number | null
  zIndex: number | null
  scale: number | null
  offsetX: number | null
  offsetY: number | null
}

export interface ReferenceImage extends ImageItem, ReferenceLayout {}

export interface ReferenceSessionSummary {
  id: number
  name: string
  createdAt: string | null
  updatedAt: string | null
  imageCount: number
}

export interface ReferenceSession extends ReferenceSessionSummary {
  images: ReferenceImage[]
}

export interface ReferenceBatchAddResult {
  session: ReferenceSessionSummary
  added: number
  skipped: number
}

export interface ReferenceBatchRemoveResult {
  session: ReferenceSessionSummary
  removed: number
}

export interface ReferenceLayoutItem {
  imageId: number
  x: number
  y: number
  width: number
  height: number
  zIndex: number
  scale: number
  offsetX: number
  offsetY: number
}
