import request from './request'

export function getAiLogs(limit = 100) {
  return request.get('/admin/ai-logs', { params: { limit } })
}
