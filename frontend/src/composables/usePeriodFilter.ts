import type { PeriodType } from '../api/dashboard'

/**
 * 分析周期选择：季度（yyyyQn）与年度（yyyy）互转，年份候选与季度候选统一出口。
 * Implements: spec.md#REQ-12、AC-14、AC-34；plan.md#3.1 /dashboard 周期选择。
 */

export interface ParsedPeriod {
  year: number
  quarter: number
}

export interface PeriodFilter {
  years: number[]
  quarters: number[]
  parse: (periodValue: string) => ParsedPeriod
  toPeriodValue: (periodType: PeriodType, year: number, quarter: number) => string
}

export function usePeriodFilter(now: Date = new Date()): PeriodFilter {
  const currentYear = now.getFullYear()
  const currentQuarter = Math.floor(now.getMonth() / 3) + 1
  // 年份候选固定为从当前年份往前推的近三年（spec.md#AC-35 年视图口径）。
  const years = Array.from({ length: 3 }, (_, index) => currentYear - index)
  const quarters = [1, 2, 3, 4]

  function parse(periodValue: string): ParsedPeriod {
    const yearMatch = /(\d{4})/.exec(periodValue)
    const quarterMatch = /Q([1-4])/.exec(periodValue)
    return {
      year: yearMatch ? Number(yearMatch[1]) : currentYear,
      quarter: quarterMatch ? Number(quarterMatch[1]) : currentQuarter
    }
  }

  function toPeriodValue(periodType: PeriodType, year: number, quarter: number): string {
    return periodType === 'YEAR' ? String(year) : `${year}Q${quarter}`
  }

  return { years, quarters, parse, toPeriodValue }
}
