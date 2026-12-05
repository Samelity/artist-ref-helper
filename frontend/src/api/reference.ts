import { javaHttp } from './http'
import type {
  ReferenceBatchAddResult,
  ReferenceBatchRemoveResult,
  ReferenceLayoutItem,
  ReferenceSession,
  ReferenceSessionSummary,
} from '@/types/reference'

export async function listReferenceSessions(): Promise<ReferenceSessionSummary[]> {
  const resp = await javaHttp.get<ReferenceSessionSummary[]>('/api/reference-sessions')
  return resp.data
}

export async function createReferenceSession(name?: string): Promise<ReferenceSessionSummary> {
  const resp = await javaHttp.post<ReferenceSessionSummary>('/api/reference-sessions', { name })
  return resp.data
}

export async function getReferenceSession(id: number): Promise<ReferenceSession> {
  const resp = await javaHttp.get<ReferenceSession>(`/api/reference-sessions/${id}`)
  return resp.data
}

export async function renameReferenceSession(
  id: number,
  name: string,
): Promise<ReferenceSessionSummary> {
  const resp = await javaHttp.put<ReferenceSessionSummary>(`/api/reference-sessions/${id}`, {
    name,
  })
  return resp.data
}

export async function deleteReferenceSession(id: number): Promise<void> {
  await javaHttp.delete(`/api/reference-sessions/${id}`)
}

export async function addImagesToReference(
  sessionId: number,
  imageIds: number[],
): Promise<ReferenceBatchAddResult> {
  const resp = await javaHttp.post<ReferenceBatchAddResult>(
    `/api/reference-sessions/${sessionId}/images/batch`,
    { imageIds },
  )
  return resp.data
}

export async function removeImagesFromReference(
  sessionId: number,
  imageIds: number[],
): Promise<ReferenceBatchRemoveResult> {
  const resp = await javaHttp.post<ReferenceBatchRemoveResult>(
    `/api/reference-sessions/${sessionId}/images/remove-batch`,
    { imageIds },
  )
  return resp.data
}

export async function saveReferenceLayout(
  sessionId: number,
  items: ReferenceLayoutItem[],
): Promise<ReferenceSessionSummary> {
  const resp = await javaHttp.put<ReferenceSessionSummary>(
    `/api/reference-sessions/${sessionId}/layout`,
    { items },
  )
  return resp.data
}
