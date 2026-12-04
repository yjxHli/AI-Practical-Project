import { request } from './http'

/**
 * 需求预测 API（统计时序模型：下一季度/下一年）。
 * Implements: plan.md#3.2 /api/v1/analysis/prediction；spec.md#REQ-72、AC-98。
 */

export type PredictionHorizon = 'QUARTER' | 'YEAR'

export interface PredictionQuery {
  horizon: PredictionHorizon
  region?: string
  industry?: string
  jobFamily?: string
}

export interface PredictionVO {
  periodType: PredictionHorizon
  targetPeriod: string
  predictedValue: number
  trendDirection: string
  growthHint: string
  mape: number
  mapeWithinThreshold: boolean
  mapeNote: string
  modelVersion: string
  generatedAt: string
}

export function fetchPrediction(query: PredictionQuery): Promise<PredictionVO> {
  return request<PredictionVO>({
    url: '/analysis/prediction',
    method: 'get',
    params: {
      horizon: query.horizon,
      region: query.region || undefined,
      industry: query.industry || undefined,
      jobFamily: query.jobFamily || undefined
    }
  })
}
