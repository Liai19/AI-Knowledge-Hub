import request from './request'

export function indexDocument(documentId) {
  return request.post(`/documents/${documentId}/index`)
}

export function reindexDocument(documentId) {
  return request.post(`/documents/${documentId}/reindex`)
}

export function searchChunks(data) {
  return request.post('/search', data)
}
