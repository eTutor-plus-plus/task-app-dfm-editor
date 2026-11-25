<script setup lang="ts">
import { ref } from 'vue'
import { translate, type Locale, type TranslationKey } from '../i18n'

const props = defineProps<{ locale: Locale; hasContent: boolean }>()
const emit = defineEmits<{
  import: [text: string]
  error: [message: TranslationKey | null]
}>()

type ReadResult = { text: string } | { error: TranslationKey }

// Same limit as dfm.editor.max-request-bytes in the backend, which rejects larger sources anyway.
const maxImportBytes = 102_400
const allowedExtensions = ['.dfm', '.txt']

const fileInput = ref<HTMLInputElement | null>(null)

async function readSource(file: File): Promise<ReadResult> {
  if (!allowedExtensions.some((extension) => file.name.toLowerCase().endsWith(extension))) {
    return { error: 'importUnsupported' }
  }
  if (file.size > maxImportBytes) return { error: 'importTooLarge' }
  try {
    const text = new TextDecoder('utf-8', { fatal: true }).decode(await file.arrayBuffer())
    return text.includes('\0') ? { error: 'importUnreadable' } : { text }
  } catch {
    return { error: 'importUnreadable' }
  }
}

async function importFile(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  // Reset so that selecting the same file again triggers another import.
  input.value = ''
  emit('error', null)
  if (!file) return

  const result = await readSource(file)
  if ('error' in result) {
    emit('error', result.error)
    return
  }
  if (props.hasContent && !window.confirm(translate(props.locale, 'importConfirm'))) return
  emit('import', result.text)
}
</script>

<template>
  <button
    class="import-button"
    type="button"
    :aria-label="translate(locale, 'importFile')"
    :title="translate(locale, 'importFile')"
    @click="fileInput?.click()"
  >
    <svg viewBox="0 0 24 24" aria-hidden="true">
      <path d="M12 15V3m-4 4 4-4 4 4M5 17v3h14v-3" />
    </svg>
  </button>
  <input ref="fileInput" type="file" accept=".dfm,.txt,text/plain" hidden @change="importFile" />
</template>
