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
    let output
    if (prompt.includes('技能抽取器')) {
      output = { skills: ['Java', 'SQL'], tools: ['Git'], engineeringAbilities: ['单元测试'], confidence: '90%' }
    } else if (prompt.includes('招聘数据技能分析师')) {
      output = {
        summary: '技能需求向数据与 AI 集中，建议同步加强 Java 与数据库课程供给',
        emergingSkills: ['Java', 'SQL'],
        confidencePct: 88.5,
        confidenceBenchmarkGapPp: 2.3,
        skillChanges: [
          { skillName: 'Java', growthPct: 12.5 },
          { skillName: 'SQL', growthPct: 8.2 }
        ]
      }
    } else if (prompt.includes('AI 协同岗位')) {
      output = { aiCollab: false, subtype: null }
    } else if (prompt.includes('软数智云')) {
      output = { aiFlag: 1 }
    } else if (prompt.includes('岗位族编码')) {
      output = { jobFamily: 'SOFTWARE_RD' }
    } else {
      output = {}
    }
    res.writeHead(200, { 'Content-Type': 'application/json' })
    res.end(JSON.stringify({ output: JSON.stringify(output), tokenUsage: 10 }))
  })
})

server.listen(9999, '127.0.0.1', () => console.log('model-stub listening on 127.0.0.1:9999'))
