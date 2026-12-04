import { describe, expect, it } from 'vitest'
import * as XLSX from 'xlsx'
import {
  BATCH_THRESHOLD_BYTES,
  FRONTEND_PARSE_LIMIT_BYTES,
  parseImportFile
} from './importFilePreview'

/**
 * 浏览器端导入文件解析测试（≤50MB 本地解析、>50MB 跳过、必填字段识别、异常兜底）。
 * 依据：spec.md#REQ-03、NFR-12、AC-100（v2.50.0）；plan.md#3.79.0。
 */

function csvFile(content: string, name = 'jobs.csv'): File {
  return new File([content], name)
}

describe('parseImportFile', () => {
  it('CSV 完整表头：返回行列数与必填字段齐全', async () => {
    const file = csvFile(
      '公司名称,岗位名称,工作城市,行业分类,技能要求,发布日期\n'
      + 'A公司,Java开发,南京,互联网,Java,2026-11-01\n'
    )

    const result = await parseImportFile(file)

    expect(result.kind).toBe('parsed')
    if (result.kind === 'parsed') {
      expect(result.rowCount).toBe(1)
      expect(result.columnCount).toBe(6)
      expect(result.missingRequiredFields).toEqual([])
    }
  })

  it('CSV 缺列：按 6 项必填识别缺失字段（含别名归一）', async () => {
    const file = csvFile(
      '公司名称,岗位名称,工作地点,行业,发布日期\n'
      + 'A公司,Java开发,南京,互联网,2026-11-01\n'
    )

    const result = await parseImportFile(file)

    expect(result.kind).toBe('parsed')
    if (result.kind === 'parsed') {
      expect(result.missingRequiredFields).toEqual(['技能要求'])
    }
  })

  it('JSON 对象数组与 { data: [] } 结构均可解析', async () => {
    const arrayFile = new File([
      JSON.stringify([{ 公司名称: 'A公司', 岗位名称: 'Java开发', 工作城市: '南京' }])
    ], 'jobs.json')
    const arrayResult = await parseImportFile(arrayFile)
    expect(arrayResult.kind).toBe('parsed')
    if (arrayResult.kind === 'parsed') {
      expect(arrayResult.rowCount).toBe(1)
      expect(arrayResult.missingRequiredFields).toContain('发布日期')
    }

    const wrappedFile = new File([
      JSON.stringify({ data: [{ 公司名称: 'A公司' }, { 公司名称: 'B公司' }] })
    ], 'wrapped.json')
    const wrappedResult = await parseImportFile(wrappedFile)
    expect(wrappedResult.kind).toBe('parsed')
    if (wrappedResult.kind === 'parsed') {
      expect(wrappedResult.rowCount).toBe(2)
    }
  })

  it('JSON 非法：显式兜底提示，不伪造成功', async () => {
    const result = await parseImportFile(new File(['{bad json'], 'jobs.json'))

    expect(result.kind).toBe('failed')
    if (result.kind === 'failed') {
      expect(result.reason).toContain('前端解析受限')
    }
  })

  it('XLSX 解析：读取首个工作表的行列数', async () => {
    const workbook = XLSX.utils.book_new()
    XLSX.utils.book_append_sheet(workbook, XLSX.utils.aoa_to_sheet([
      ['公司名称', '岗位名称', '工作城市', '行业分类', '技能要求', '发布日期'],
      ['A公司', 'Java开发', '南京', '互联网', 'Java', '2026-11-01']
    ]), '数据')
    const buffer = XLSX.write(workbook, { type: 'array', bookType: 'xlsx' }) as ArrayBuffer

    const result = await parseImportFile(new File([buffer], 'jobs.xlsx'))

    expect(result.kind).toBe('parsed')
    if (result.kind === 'parsed') {
      expect(result.rowCount).toBe(1)
      expect(result.columnCount).toBe(6)
    }
  })

  it('超过 50MB 不本地解析：超过 500MB 标记分批', async () => {
    const file = csvFile('公司名称\nA公司\n')
    Object.defineProperty(file, 'size', { value: FRONTEND_PARSE_LIMIT_BYTES + 1 })
    const result = await parseImportFile(file)
    expect(result).toEqual({ kind: 'skipped', batch: false })

    const batchFile = csvFile('公司名称\nA公司\n')
    Object.defineProperty(batchFile, 'size', { value: BATCH_THRESHOLD_BYTES + 1 })
    const batchResult = await parseImportFile(batchFile)
    expect(batchResult).toEqual({ kind: 'skipped', batch: true })
  })

  it('不支持的格式：显式失败', async () => {
    const result = await parseImportFile(new File(['abc'], 'jobs.txt'))

    expect(result.kind).toBe('failed')
    if (result.kind === 'failed') {
      expect(result.reason).toContain('不支持的文件格式')
    }
  })
})
