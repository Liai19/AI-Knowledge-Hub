import request from './request'

export function getDashboardStats() {
  return request.get('/dashboard/stats')
}

export function getDashboardAiStats() {
  return request.get('/dashboard/ai-stats')
}
