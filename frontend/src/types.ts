export type DfmNodeType = 'FACT' | 'DIMENSION' | 'LEVEL' | 'DESCRIPTIVE' | 'SHARED' | 'CROSS'

export interface DfmNode {
  id: string
  label: string
  type: DfmNodeType
  optional: boolean
  details: string[]
}

export interface DfmEdge {
  source: string
  target: string
  connectionType: string
  optional: boolean
  label?: string | null
  parallelOffset?: number
}

export interface DfmGraph {
  nodes: DfmNode[]
  edges: DfmEdge[]
}

export interface ParseError {
  message: string
  line?: number | null
  column?: number | null
  code?: string | null
  endLine?: number | null
  endColumn?: number | null
  sourceFragment?: string | null
  suggestedCorrection?: string | null
}

export interface ParseErrorResponse {
  errors: ParseError[]
}
