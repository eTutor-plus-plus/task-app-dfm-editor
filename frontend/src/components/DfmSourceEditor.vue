<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { basicSetup, EditorView } from 'codemirror'
import { indentWithTab } from '@codemirror/commands'
import { foldService, StreamLanguage } from '@codemirror/language'
import { setDiagnostics } from '@codemirror/lint'
import { countColumn, EditorState, RangeSet, StateEffect, StateField } from '@codemirror/state'
import { GutterMarker, keymap, lineNumberMarkers } from '@codemirror/view'
import { toDiagnostics } from '../diagnostics'
import { translate, type Locale, type TranslationKey } from '../i18n'
import type { ParseError } from '../types'
import CopyButton from './CopyButton.vue'
import ImportButton from './ImportButton.vue'

// errors: the errors of the current content that are marked in the editor
const props = defineProps<{ modelValue: string; locale: Locale; errors?: readonly ParseError[] }>()
const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

const host = ref<HTMLDivElement | null>(null)
const importError = ref<TranslationKey | null>(null)
let editor: EditorView | undefined

class ErrorLineMarker extends GutterMarker {
  readonly messages: string[]

  constructor(messages: string[]) {
    super()
    this.messages = messages
  }

  eq(other: ErrorLineMarker) {
    return this.messages.length === other.messages.length
      && this.messages.every((message, index) => message === other.messages[index])
  }

  toDOM() {
    const marker = document.createElement('span')
    marker.className = 'cm-errorLineMarker'
    marker.title = this.messages.join('\n')
    marker.setAttribute('aria-label', this.messages.join('; '))
    return marker
  }
}

const setErrorLines = StateEffect.define<readonly ParseError[]>()
const errorLineMarkers = StateField.define<RangeSet<GutterMarker>>({
  create: () => RangeSet.empty,
  update(markers, transaction) {
    if (transaction.docChanged) markers = RangeSet.empty
    for (const effect of transaction.effects) {
      if (!effect.is(setErrorLines)) continue
      const byLine = new Map<number, string[]>()
      for (const error of effect.value) {
        if (!Number.isInteger(error.line) || error.line == null || error.line < 1
          || error.line > transaction.state.doc.lines) continue
        const messages = byLine.get(error.line) ?? []
        messages.push(error.message)
        byLine.set(error.line, messages)
      }
      markers = RangeSet.of(Array.from(byLine, ([line, messages]) =>
        new ErrorLineMarker(messages).range(transaction.state.doc.line(line).from)), true)
    }
    return markers
  },
  provide: (field) => lineNumberMarkers.from(field),
})

// markers in front of a level name, e.g. {descriptive} zipCode
const LEVEL_MARKERS = new Set(['descriptive', 'shared', 'cross'])

const dfmLanguage = StreamLanguage.define({
  token(stream) {
    if (stream.eatSpace()) return null
    if (stream.match(/\/\/.*/)) return 'comment'
    if (stream.match(/\b(?:fact|dimension|hierarchy|descriptive|shared|cross)\b/i)) return 'keyword'
    if (stream.match(/\[[A-Za-z0-9_]*\]/)) return 'string'
    if (stream.match(/->|[-=]/)) return 'operator'
    if (stream.match(/[{}();]/)) return 'bracket'
    if (stream.match(/[A-Za-z0-9_]+/)) return 'variableName'
    stream.next()
    return null
  },
  languageData: { commentTokens: { line: '//' } },
})

// A line can be folded when the following lines are indented deeper; the closing line stays visible.
const indentationFolding = foldService.of((state, lineStart, lineEnd) => {
  const { doc } = state
  const line = doc.lineAt(lineStart)
  if (line.text.trim() === '') return null
  const indentOf = (text: string) => countColumn(/^\s*/.exec(text)![0], state.tabSize)
  const baseIndent = indentOf(line.text)
  let foldEnd = -1
  for (let number = line.number + 1; number <= doc.lines; number += 1) {
    const next = doc.line(number)
    if (next.text.trim() === '') continue
    if (indentOf(next.text) <= baseIndent) break
    foldEnd = next.to
  }
  return foldEnd > lineEnd ? { from: lineEnd, to: foldEnd } : null
})

function prettifyDfm(source: string) {
  const tokens: string[] = []
  const commentOnOwnLine = new Set<number>()
  let previousEnd = 0
  for (const match of source.matchAll(/\/\/[^\n]*|[-=]\[[^\s[\]]*\](?:->|-|=)|->|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|[{}();=,-]|(?:(?!\/\/)[^\s{}();=,-])+/g)) {
    if (match[0].startsWith('//')) {
      const gap = source.slice(previousEnd, match.index)
      if (tokens.length === 0 || gap.includes('\n')) commentOnOwnLine.add(tokens.length)
      tokens.push(match[0].trimEnd())
    } else {
      tokens.push(match[0])
    }
    previousEnd = match.index + match[0].length
  }
  let output = ''
  let indent = 0

  function startLine() {
    if (output.length === 0 || output.endsWith('\n')) {
      output += '  '.repeat(indent)
    }
  }

  function trimTrailingSpaces() {
    output = output.replace(/[ \t]+$/, '')
  }

  for (let index = 0; index < tokens.length; index += 1) {
    const token = tokens[index]

    if (token.startsWith('//')) {
      if (commentOnOwnLine.has(index)) {
        trimTrailingSpaces()
        if (output.length > 0 && !output.endsWith('\n')) output += '\n'
        startLine()
        output += `${token}\n`
      } else {
        trimTrailingSpaces()
        output = output.endsWith('\n') ? output.slice(0, -1) : output
        output += ` ${token}\n`
      }
      continue
    }

    if (token === '{' && LEVEL_MARKERS.has(tokens[index + 1]?.toLowerCase() ?? '') && tokens[index + 2] === '}') {
      startLine()
      if (output.length > 0 && !output.endsWith(' ') && !output.endsWith('\n')) output += ' '
      output += `{${tokens[index + 1]}}`
      index += 2
      continue
    }

    if (token === '{') {
      trimTrailingSpaces()
      output += ' {\n'
      indent += 1
      continue
    }

    if (token === '}') {
      trimTrailingSpaces()
      if (output.length > 0 && !output.endsWith('\n')) output += '\n'
      indent = Math.max(0, indent - 1)
      startLine()
      output += '}'
      if (tokens[index + 1] === ';') {
        output += ';'
        index += 1
      }
      output += '\n'
      continue
    }

    if (token === ';') {
      trimTrailingSpaces()
      output += ';\n'
      continue
    }

    if (token === '-' || token === '=' || token === '->' || /^[-=]\[[^\s[\]]*\](?:->|-|=)$/.test(token)) {
      trimTrailingSpaces()
      output += ` ${token} `
      continue
    }

    if (token === ',') {
      trimTrailingSpaces()
      output += ', '
      continue
    }

    if (token === ')') {
      trimTrailingSpaces()
      output += ')'
      continue
    }

    startLine()
    if (output.length > 0 && !output.endsWith(' ') && !output.endsWith('\n') && !output.endsWith('(')) {
      output += ' '
    }
    output += token
  }

  return output.trimEnd() + (output.trim().length > 0 ? '\n' : '')
}

function prettify() {
  if (!editor) return
  const formatted = prettifyDfm(editor.state.doc.toString())
  if (formatted === editor.state.doc.toString()) return

  editor.dispatch({
    changes: { from: 0, to: editor.state.doc.length, insert: formatted },
    selection: { anchor: formatted.length },
  })
  editor.focus()
}

watch(() => props.modelValue, (value) => {
  importError.value = null
  if (!editor || editor.state.doc.toString() === value) return
  editor.dispatch({
    changes: { from: 0, to: editor.state.doc.length, insert: value },
  })
})

function markErrors() {
  if (!editor) return
  const errors = props.errors ?? []
  editor.dispatch(
    setDiagnostics(editor.state, toDiagnostics(editor.state.doc, errors)),
    { effects: setErrorLines.of(errors) },
  )
}

watch(() => props.errors, (errors, previous) => {
  if (!errors?.length && !previous?.length) return
  markErrors()
})

// A transaction keeps the replaced content reachable through the editor's undo history.
function importSource(text: string) {
  if (!editor) return
  editor.dispatch({
    changes: { from: 0, to: editor.state.doc.length, insert: text },
    selection: { anchor: 0 },
    scrollIntoView: true,
  })
  editor.focus()
}

onMounted(() => {
  if (!host.value) return

  editor = new EditorView({
    parent: host.value,
    state: EditorState.create({
      doc: props.modelValue,
      extensions: [
        basicSetup,
        keymap.of([indentWithTab]),
        dfmLanguage,
        indentationFolding,
        errorLineMarkers,
        EditorView.updateListener.of((update) => {
          if (update.docChanged) emit('update:modelValue', update.state.doc.toString())
        }),
        EditorView.theme({
          '&': { height: '100%', fontSize: '14px' },
          '.cm-scroller': { fontFamily: 'ui-monospace, Consolas, monospace' },
          '.cm-content': { padding: '16px 0' },
          '.cm-gutters': { backgroundColor: '#f8fafc', border: 'none' },
          '.cm-lineNumbers .cm-gutterElement': { padding: '0 8px 0 14px' },
          '.cm-errorLineMarker': {
            display: 'inline-block',
            width: '8px',
            height: '8px',
            borderRadius: '50%',
            backgroundColor: '#dc2626',
            verticalAlign: 'middle',
          },
          '.cm-foldGutter .cm-gutterElement': {
            padding: '0 10px 0 2px',
            cursor: 'pointer',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            color: '#64748b',
          },
          '.cm-foldGutter .cm-gutterElement:hover': { color: '#0f172a' },
          '.cm-foldGutter span': {
            display: 'block',
            boxSizing: 'border-box',
            width: '7px',
            height: '7px',
            fontSize: '0',
            borderRight: '1.5px solid currentColor',
            borderBottom: '1.5px solid currentColor',
          },
          '.cm-foldGutter span[title="Fold line"]': { transform: 'translateY(-2px) rotate(45deg)' },
          '.cm-foldGutter span[title="Unfold line"]': { transform: 'translateX(-1px) rotate(-45deg)' },
          '.cm-line': { padding: '0 8px 0 10px' },
        }),
      ],
    }),
  })
  if (props.errors?.length) markErrors()
})

onBeforeUnmount(() => editor?.destroy())
</script>

<template>
  <div class="source-editor-container">
    <div class="editor-toolbar">
      <div class="editor-format-actions">
        <ImportButton
          :locale="locale"
          :has-content="modelValue.trim() !== ''"
          @import="importSource"
          @error="importError = $event"
        />
        <button class="format-button" type="button" :title="translate(locale, 'formatSource')" @click="prettify">
          {{ translate(locale, locale === 'de' ? 'format' : 'prettify') }}
        </button>
        <CopyButton
          :text="modelValue"
          :label="translate(locale, 'copySource')"
          :success-message="translate(locale, 'sourceCopied')"
          :error-message="translate(locale, 'sourceCopyFailed')"
        />
      </div>
    </div>
    <p v-if="importError" class="import-error" role="alert">{{ translate(locale, importError) }}</p>
    <div ref="host" class="source-editor" :aria-label="translate(locale, 'editorLabel')" />
  </div>
</template>
