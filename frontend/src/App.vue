<script setup lang="ts">
import { computed, defineAsyncComponent, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import packageInfo from '../package.json'
import type { DfmGraph, ParseError, ParseErrorResponse } from './types'
import { translate, type Locale } from './i18n'

const DfmGraphView = defineAsyncComponent(() => import('./components/DfmGraphView.vue'))
const DfmSourceEditor = defineAsyncComponent(() => import('./components/DfmSourceEditor.vue'))
const editorVersion = packageInfo.version

const example = `fact Sales {
    Revenue;
    {descriptive} Salesperson;
};

dimension Time {
    Time - Day - Month - Year;
};

Sales - Time;
`

const source = ref(example)
const locale = ref<Locale>('de')
const graph = ref<DfmGraph | null>(null)
const lastRenderedSource = ref<string | null>(null)
const parseErrors = ref<ParseError[]>([])
// the source the errors were reported for; the markers in the editor fit only this text
const parseErrorSource = ref('')
const markedErrors = computed(() => (parseErrorSource.value === source.value ? parseErrors.value : []))
const isLoading = ref(false)
const status = computed(() => {
  if (isLoading.value) return translate(locale.value, 'analyzing')
  if (parseErrors.value.length === 1) return translate(locale.value, 'parseErrorStatusOne')
  if (parseErrors.value.length > 1) {
    return translate(locale.value, 'parseErrorStatusMany', { count: parseErrors.value.length })
  }
  if (graph.value && lastRenderedSource.value !== source.value) {
    return translate(locale.value, 'changesNotRun')
  }
  return translate(locale.value, 'ready')
})
const elementCount = computed(() => {
  if (!graph.value) return null
  return graph.value.nodes.length === 1
    ? translate(locale.value, 'oneElement')
    : translate(locale.value, 'manyElements', { count: graph.value.nodes.length })
})

let requestController: AbortController | undefined

function warnBeforeUnload(event: BeforeUnloadEvent) {
  event.preventDefault()
  event.returnValue = true
}

function resetEditor() {
  requestController?.abort()
  requestController = undefined
  source.value = ''
  graph.value = null
  lastRenderedSource.value = ''
  parseErrors.value = []
  isLoading.value = false
}

function isParseError(value: unknown): value is ParseError {
  return typeof value === 'object'
    && value !== null
    && 'message' in value
    && typeof value.message === 'string'
    && (!('line' in value) || value.line === null || typeof value.line === 'number')
    && (!('column' in value) || value.column === null || typeof value.column === 'number')
    && (!('endLine' in value) || value.endLine === null || typeof value.endLine === 'number')
    && (!('endColumn' in value) || value.endColumn === null || typeof value.endColumn === 'number')
    && (!('code' in value) || value.code === null || typeof value.code === 'string')
    && (!('sourceFragment' in value) || value.sourceFragment === null || typeof value.sourceFragment === 'string')
    && (!('suggestedCorrection' in value) || value.suggestedCorrection === null || typeof value.suggestedCorrection === 'string')
}

function isParseErrorResponse(value: unknown): value is ParseErrorResponse {
  return typeof value === 'object'
    && value !== null
    && 'errors' in value
    && Array.isArray(value.errors)
    && value.errors.length > 0
    && value.errors.every(isParseError)
}

function isDfmGraph(value: unknown): value is DfmGraph {
  if (typeof value !== 'object' || value === null || !('nodes' in value) || !('edges' in value)) {
    return false
  }
  return Array.isArray(value.nodes)
    && value.nodes.every((node) =>
      typeof node === 'object'
      && node !== null
      && 'id' in node
      && typeof node.id === 'string'
      && 'label' in node
      && typeof node.label === 'string'
      && 'type' in node
      && typeof node.type === 'string')
    && Array.isArray(value.edges)
    && value.edges.every((edge) =>
      typeof edge === 'object'
      && edge !== null
      && 'source' in edge
      && typeof edge.source === 'string'
      && 'target' in edge
      && typeof edge.target === 'string'
      && !(edge.source === edge.target && 'connectionType' in edge && edge.connectionType === 'MULTIPLE'))
}

async function visualize() {
  requestController?.abort()
  const controller = new AbortController()
  requestController = controller
  const sourceToVisualize = source.value
  isLoading.value = true
  parseErrors.value = []

  try {
    const response = await fetch('/api/dfm/parse', {
      method: 'POST',
      headers: { 'Content-Type': 'text/plain', 'Accept-Language': locale.value },
      body: sourceToVisualize,
      signal: controller.signal,
    })
    const body: unknown = await response.json()

    if (!response.ok) {
      parseErrors.value = isParseErrorResponse(body)
        ? body.errors
        : [{ message: translate(locale.value, 'requestFailed', { status: response.status }) }]
      parseErrorSource.value = sourceToVisualize
      graph.value = null
      return
    }

    if (!isDfmGraph(body)) {
      parseErrors.value = [{ message: translate(locale.value, 'invalidGraph') }]
      graph.value = null
      return
    }
    graph.value = body
    lastRenderedSource.value = sourceToVisualize
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') return
    parseErrors.value = [{ message: translate(locale.value, 'visualizationFailed') }]
    graph.value = null
  } finally {
    if (!controller.signal.aborted) isLoading.value = false
  }
}

watch(source, () => {
  parseErrors.value = []
})

watch(locale, (selectedLocale) => {
  document.documentElement.lang = selectedLocale
  document.querySelector('meta[name="description"]')?.setAttribute(
    'content',
    translate(selectedLocale, 'appDescription'),
  )
  // the texts of the errors come from the backend in the requested language; the source has not changed since
  // (a change clears the errors), so requesting the same model again yields them in the selected language
  if (parseErrors.value.length > 0) void visualize()
})

onMounted(() => {
  window.addEventListener('beforeunload', warnBeforeUnload)
})

onBeforeUnmount(() => {
  requestController?.abort()
  window.removeEventListener('beforeunload', warnBeforeUnload)
})
</script>

<template>
  <main class="app-shell">
    <header class="topbar">
      <div>
        <p class="eyebrow">DIMENSIONAL FACT MODEL</p>
        <h1>DFM Editor</h1>
      </div>
      <div class="topbar-actions">
        <span id="language-label" class="language-label">{{ translate(locale, 'language') }}</span>
        <div class="language-switch" role="group" aria-labelledby="language-label">
          <button
            class="language-button"
            type="button"
            lang="de"
            :aria-label="translate(locale, 'languageGerman')"
            :aria-pressed="locale === 'de'"
            :title="translate(locale, 'languageGerman')"
            @click="locale = 'de'"
          >DE</button>
          <button
            class="language-button"
            type="button"
            lang="en"
            :aria-label="translate(locale, 'languageEnglish')"
            :aria-pressed="locale === 'en'"
            :title="translate(locale, 'languageEnglish')"
            @click="locale = 'en'"
          >EN</button>
        </div>
      </div>
    </header>

    <div class="workspace">
      <section class="panel editor-panel" aria-labelledby="editor-title">
        <div class="panel-heading">
          <div class="editor-heading-content">
            <p class="eyebrow">{{ translate(locale, 'input') }}</p>
            <h2 id="editor-title">{{ translate(locale, 'notation') }}</h2>
          </div>
          <span class="status-indicator" :class="{ 'has-error': parseErrors.length }">
            {{ status }}
          </span>
        </div>
        <DfmSourceEditor v-model="source" :locale="locale" :errors="markedErrors" />
        <div class="editor-actions">
          <button class="run-button" type="button" :disabled="isLoading" @click="visualize">
            {{ translate(locale, 'execute') }}
          </button>
          <button class="reset-button" type="button" @click="resetEditor">
            {{ translate(locale, 'resetEditor') }}
          </button>
        </div>
      </section>

      <section class="panel graph-panel" aria-labelledby="graph-title">
        <div class="panel-heading">
          <div>
            <p class="eyebrow">{{ translate(locale, 'preview') }}</p>
            <h2 id="graph-title">{{ translate(locale, 'graphTitle') }}</h2>
          </div>
          <span v-if="elementCount" class="graph-count">{{ elementCount }}</span>
        </div>
        <div v-if="parseErrors.length" class="error-message" role="alert">
          <ul class="error-list">
            <li v-for="(error, index) in parseErrors" :key="index">
              <strong>{{ error.message }}</strong>
              <span v-if="error.line">
                {{ translate(locale, 'lineColumn', { line: error.line, column: error.column ?? '?' }) }}
              </span>
            </li>
          </ul>
        </div>
        <DfmGraphView :graph="graph" :locale="locale" />
      </section>
    </div>

    <footer class="app-footer">
      <span>{{ translate(locale, 'editorVersion', { version: editorVersion }) }}</span>
      <a
        href="https://www.dke.uni-linz.ac.at/legal_notice.html?lang=de"
        target="_blank"
        rel="noopener noreferrer"
      >
        {{ translate(locale, 'legalNotice') }}
      </a>
    </footer>
  </main>
</template>
