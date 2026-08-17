import request from './request'

export function getConversations() {
  return request.get('/conversations')
}

export function getConversation(id) {
  return request.get(`/conversations/${id}`)
}

export function deleteConversation(id) {
  return request.delete(`/conversations/${id}`)
}

export function getMessages(conversationId) {
  return request.get(`/conversations/${conversationId}/messages`)
}

export function createConversation(data) {
  return request.post('/conversations', data)
}

export function sendChat(data) {
  return request.post('/chat', data)
}
