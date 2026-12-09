import type { Diagnostic } from '@codemirror/lint'
import type { Text } from '@codemirror/state'
import type { ParseError } from './types'

const WORD_CHARACTER = /[\p{L}\p{N}_]/u
const WHITESPACE = /\s/

function codePointAt(doc: Text, position: number): string {
  const text = doc.sliceString(position, Math.min(position + 2, doc.length))
  return text === '' ? '' : String.fromCodePoint(text.codePointAt(0)!)
}

function codePointBefore(doc: Text, position: number): string {
  const text = doc.sliceString(Math.max(position - 2, 0), position)
  if (text === '') return ''
  const last = text.codePointAt(text.length - 1)!
  // a lone low surrogate belongs to the high surrogate in front of it
  return text.length === 2 && last >= 0xdc00 && last <= 0xdfff && text.codePointAt(0)! > 0xffff
    ? text
    : text.slice(-1)
}

// The backend reports the start of the offending token. The marker covers the word that starts there or, for other
// tokens such as ';' or '}', the single character. Behind the end of a line or of the input nothing can be marked,
// so the last visible token in front of that position is marked instead.
function markerRange(doc: Text, lineNumber: number, column: number): { from: number; to: number } | null {
  const line = doc.line(lineNumber)
  const start = Math.min(line.from + Math.max(column, 1) - 1, line.to)
  const character = start < line.to ? codePointAt(doc, start) : ''

  if (character !== '' && WORD_CHARACTER.test(character)) {
    let end = start + character.length
    while (end < line.to && WORD_CHARACTER.test(codePointAt(doc, end))) end += codePointAt(doc, end).length
    return { from: start, to: end }
  }
  if (character !== '' && !WHITESPACE.test(character)) {
    return { from: start, to: start + character.length }
  }

  let end = start
  while (end > 0 && WHITESPACE.test(codePointBefore(doc, end))) end -= codePointBefore(doc, end).length
  if (end === 0) return null
  let from = end - codePointBefore(doc, end).length
  if (WORD_CHARACTER.test(codePointBefore(doc, end))) {
    while (from > 0 && WORD_CHARACTER.test(codePointBefore(doc, from))) from -= codePointBefore(doc, from).length
  }
  return { from, to: end }
}

/**
 * Converts the errors reported by the backend into markers for the editor. Errors without a position are skipped;
 * they are only shown in the list of errors.
 */
export function toDiagnostics(doc: Text, errors: readonly ParseError[]): Diagnostic[] {
  const diagnostics: Diagnostic[] = []
  for (const error of errors) {
    if (!error.line || error.line < 1 || error.line > doc.lines) continue
    const range = markerRange(doc, error.line, error.column ?? 1)
    if (range) diagnostics.push({ ...range, severity: 'error', message: error.message })
  }
  return diagnostics
}
