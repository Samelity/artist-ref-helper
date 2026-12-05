import { ref } from 'vue'
import { useMessage } from 'naive-ui'
import { useReferenceStore } from '@/stores/reference'
import { apiErrorMessage } from '@/api/http'

export function useAddToReference() {
  const message = useMessage()
  const store = useReferenceStore()
  const adding = ref(false)

  async function addToReference(imageIds: number[]) {
    if (!imageIds.length || adding.value) return
    adding.value = true
    try {
      const result = await store.addImages(imageIds)
      if (result.added > 0) {
        const skip = result.skipped > 0 ? `，${result.skipped} 张已在其中` : ''
        message.success(
          `已加入参考台「${result.session.name}」${skip}，共 ${result.session.imageCount} 张`,
        )
      } else {
        message.info(`所选图片均已在参考台「${result.session.name}」中`)
      }
    } catch (e: unknown) {
      message.error('加入参考台失败：' + apiErrorMessage(e))
    } finally {
      adding.value = false
    }
  }

  return { adding, addToReference }
}
