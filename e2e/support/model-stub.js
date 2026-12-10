#!/usr/bin/env node
/**
 * E2E 打标模型桩：在 :9999 模拟大模型响应，供 M2/M3 在无外部 LLM 时完成异步打标。
 * 请求体 {prompt}；响应 {output, tokenUsage}，output 为约定 JSON 字符串。
 */
const http = require('node:http')

const server = http.createServer((req, res) => {
  let body = ''
  req.on('data', (chunk) => { body += chunk })
  req.on('end', () => {
    let prompt = ''
    try { prompt = JSON.parse(body).prompt || '' } catch { prompt = '' }
    const tag = (name, evidence) => ({ name, evidence, aiSignal: 0 })
    let output
    if (prompt.includes('技能抽取器') && prompt.includes('id=')) {
      // 批量技能抽取：results 必须覆盖所有输入 id。
      const ids = [...new Set([...prompt.matchAll(/id=(\d+)/g)].map((match) => Number(match[1])))]
      output = {
        results: ids.map((id) => ({
          id,
          skills: [tag('Java', '岗位要求 Java'), tag('SQL', '岗位要求 SQL')],
          tools: [tag('Git', '使用 Git')],
          engineeringAbilities: [tag('单元测试', '要求单元测试')],
          confidence: '90%'
        }))
      }
    } else if (prompt.includes('技能抽取器')) {
      output = {
        skills: [tag('Java', '岗位要求 Java'), tag('SQL', '岗位要求 SQL')],
        tools: [tag('Git', '使用 Git')],
        engineeringAbilities: [tag('单元测试', '要求单元测试')],
        confidence: '90%'
      }
    } else if (prompt.includes('招聘数据技能分析师')) {
      output = {
        summary: '技能需求向数据与 AI 集中，建议同步加强 Java 与数据库课程供给',
        emergingSkills: ['Java', 'SQL'],
        matchedSkillPoints: [],
        confidencePct: 88.5,
        confidenceBenchmarkGapPp: 2.3,
        skillChanges: [
          { skillName: 'Java', growthPct: 12.5 },
          { skillName: 'SQL', growthPct: 8.2 }
        ],
        jobStandardizationDetail: '岗位以软件研发与数据类为主，标准岗位覆盖较完整',
        skillExtractionDetail: '技能以 Java、SQL、Git 等技术与工具为主',
        heatAnalysisDetail: 'Java 与 SQL 频次较高且保持增长',
        trendPredictionDetail: '预计数据与 AI 相关技能需求继续上升'
      }
    } else if (prompt.includes('AI 协同岗位')) {
      output = { aiCollab: false, subtype: null }
    } else if (prompt.includes('软数智云')) {
      output = { aiFlag: 1 }
    } else if (prompt.includes('岗位族编码')) {
      output = { jobFamily: 'SOFTWARE_RD' }
    } else if (prompt.includes('人才需求预测模型')) {
      output = { predictedValue: 120, trendDirection: '升', growthHint: '样本趋势稳中有升', confidencePct: 80 }
    } else if (prompt.includes('招聘数据字段映射器')) {
      output = { mappings: [] }
    } else if (prompt.includes('岗位技能标签标准化映射器')) {
      const names = [...new Set([...prompt.matchAll(/tagName=([^,\n]+)/g)].map((match) => match[1].trim()))]
      output = {
        mappings: names.map((tagName) => ({
          tagName,
          standardTagId: null,
          confidence: 0.9,
          reason: '桩未做标准化判定'
        }))
      }
    } else {
      output = {}
    }
    res.writeHead(200, { 'Content-Type': 'application/json' })
    res.end(JSON.stringify({ output: JSON.stringify(output), tokenUsage: 10 }))
  })
})

server.listen(9999, '127.0.0.1', () => console.log('model-stub listening on 127.0.0.1:9999'))
