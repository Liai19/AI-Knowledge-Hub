import request from './request'

// 健康检查接口返回原始对象（非统一包装）
export function getHealth() {
  return request.get('/health')
}
