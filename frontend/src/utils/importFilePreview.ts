/**
 * 导入文件浏览器端本地解析（≤50MB）：识别行列数、表头与必填字段缺失；
 * >50MB 不解析，提示转后台；>500MB 追加分批提示；解析异常显式兜底，不伪造成功。
 * 解析库按需动态加载，避免 xlsx 进入首屏主包。
 * Implements: spec.md#REQ-03、NFR-12、AC-100（v2.50.0）；plan.md#3.79.0。
 */

type XlsxModule = typeof import('xlsx')

let xlsxModule: Promise<XlsxModule> | null = null

function loadXlsx(): Promise<XlsxModule> {
  xlsxModule ??= import('xlsx')
  return xlsxModule
}

/** 浏览器端本地解析上限 50MB（NFR-12）。 */
export const FRONTEND_PARSE_LIMIT_BYTES = 50 * 1024 * 1024
/** 500MB 分批阈值（NFR-09/AC-87）。 */
export const BATCH_THRESHOLD_BYTES = 500 * 1024 * 1024

/** 必填字段 6 项（spec v2.50.0）。 */
export const REQUIRED_FIELD_LABELS = [
  '公司名称',
  '岗位名称',
  '工作城市',
  '行业分类',
  '技能要求',
  '发布日期'
] as const

/** 表头别名归一（与后端导入解析别名保持一致）。 */
const HEADER_ALIASES: Record<string, string> = {
  工作地点: '工作城市',
  所在城市: '工作城市',
  城市: '工作城市',
  行业: '行业分类',
  所属行业: '行业分类',
  核心技能要求: '技能要求',
  能力要求: '技能要求',
  技能标签: '技能要求',
  企业名称: '公司名称',
  公司: '公司名称',
  companyname: '公司名称',
  jobname: '岗位名称',
  worklocation: '工作城市',
  industry: '行业分类',
  skillrequirement: '技能要求',
  publishdate: '发布日期'
}

export type ImportFilePreview =
  | {
      kind: 'parsed'
      rowCount: number
      columnCount: number
      headers: string[]
      missingRequiredFields: string[]
    }
  | { kind: 'skipped'; batch: boolean }
  | { kind: 'failed'; reason: string }

export function isSupportedImportFile(fileName: string): boolean {
  return /\.(xlsx|csv|json)$/i.test(fileName)
}

/** 解析入口：格式/体积检查 → 本地解析 → 表头与必填校验。 */
export async function parseImportFile(file: File): Promise<ImportFilePreview> {
  if (!isSupportedImportFile(file.name)) {
    return { kind: 'failed', reason: '不支持的文件格式：仅支持 XLSX、CSV、JSON' }
  }
  if (file.size > FRONTEND_PARSE_LIMIT_BYTES) {
    return { kind: 'skipped', batch: file.size > BATCH_THRESHOLD_BYTES }
  }
  try {
    const table = await readTable(file)
    return {
      kind: 'parsed',
      rowCount: table.rowCount,
      columnCount: table.headers.length,
      headers: table.headers,
      missingRequiredFields: missingRequiredFields(table.headers)
    }
  } catch (error) {
    const message = error instanceof Error ? error.message : '未知解析错误'
    return { kind: 'failed', reason: `前端解析受限，请转后台处理：${message}` }
  }
}

interface ParsedTable {
  headers: string[]
  rowCount: number
}

async function readTable(file: File): Promise<ParsedTable> {
  const lower = file.name.toLowerCase()
  if (lower.endsWith('.json')) {
    return readJson(await readAsText(file))
  }
  if (lower.endsWith('.csv')) {
    return readCsv(file)
  }
  return readWorkbook(await readAsArrayBuffer(file))
}
/** 读文件字节：优先 Blob.arrayBuffer，兼容不支持该 API 的环境（如部分 jsdom 版本）。 */
function readAsArrayBuffer(file: File): Promise<ArrayBuffer> {
  if (typeof file.arrayBuffer === 'function') {
    return file.arrayBuffer()
  }
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(reader.result as ArrayBuffer)
    reader.onerror = () => reject(reader.error ?? new Error('文件读取失败'))
    reader.readAsArrayBuffer(file)
  })
}

function readAsText(file: File): Promise<string> {
  if (typeof file.text === 'function') {
    return file.text()
  }
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result ?? ''))
    reader.onerror = () => reject(reader.error ?? new Error('文件读取失败'))
    reader.readAsText(file)
  })
}

async function readWorkbook(buffer: ArrayBuffer): Promise<ParsedTable> {
  const XLSX = await loadXlsx()
  const workbook = XLSX.read(buffer, { type: 'array' })
  const sheetName = workbook.SheetNames[0]
  if (!sheetName) {
    throw new Error('文件未包含工作表')
  }
  return toTable(XLSX.utils.sheet_to_json<unknown[]>(workbook.Sheets[sheetName], {
    header: 1,
    defval: '',
    blankrows: false
  }))
}

async function readCsv(file: File): Promise<ParsedTable> {
  let text: string
  try {
    text = new TextDecoder('utf-8', { fatal: true })
      .decode(await readAsArrayBuffer(file))
      .replace(/^\uFEFF/, '')
  } catch {
    throw new Error('CSV 文件必须为 UTF-8 编码')
  }
  const XLSX = await loadXlsx()
  const workbook = XLSX.read(text, { type: 'string' })
  const sheetName = workbook.SheetNames[0]
  if (!sheetName) {
    throw new Error('文件未包含有效数据行')
  }
  return toTable(XLSX.utils.sheet_to_json<unknown[]>(workbook.Sheets[sheetName], {
    header: 1,
    defval: '',
    blankrows: false
  }))
}

function readJson(text: string): ParsedTable {
  let parsed: unknown
  try {
    parsed = JSON.parse(text)
  } catch (error) {
    throw new Error(error instanceof Error ? error.message : 'JSON 格式非法')
  }
  const list = Array.isArray(parsed)
    ? parsed
    : isRecord(parsed) && Array.isArray(parsed.data)
      ? parsed.data
      : null
  if (list === null) {
    throw new Error('JSON 需为对象数组或 { data: [] } 结构')
  }
  if (list.length === 0) {
    throw new Error('文件未解析到有效数据行')
  }
  const headers: string[] = []
  const seen = new Set<string>()
  for (const item of list) {
    if (!isRecord(item)) {
      throw new Error('JSON 数组元素必须为对象')
    }
    for (const key of Object.keys(item)) {
      if (!seen.has(key)) {
        seen.add(key)
        headers.push(key)
      }
    }
  }
  return { headers, rowCount: list.length }
}

function toTable(matrix: unknown[][]): ParsedTable {
  if (matrix.length === 0) {
    throw new Error('文件未解析到有效数据行')
  }
  const headers = (matrix[0] ?? []).map((cell) => String(cell ?? '').trim())
  const columnCount = headers.length
  if (columnCount === 0 || headers.every((header) => header === '')) {
    throw new Error('文件表头为空')
  }
  return { headers, rowCount: Math.max(0, matrix.length - 1) }
}

function missingRequiredFields(headers: string[]): string[] {
  const normalized = new Set(headers.map(normalizeHeader))
  return REQUIRED_FIELD_LABELS.filter((label) => !normalized.has(label))
}

function normalizeHeader(header: string): string {
  const trimmed = header.trim()
  const lower = trimmed.toLowerCase()
  return HEADER_ALIASES[trimmed] ?? HEADER_ALIASES[lower] ?? trimmed
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}
