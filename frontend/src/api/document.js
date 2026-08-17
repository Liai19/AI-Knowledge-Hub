import request from './request'

export function getDocuments(knowledgeBaseId) {
  return request.get(`/knowledge-bases/${knowledgeBaseId}/documents`)
}

export function getDocument(id) {
  return request.get(`/documents/${id}`)
}

export function getDocumentChunks(documentId) {
  return request.get(`/documents/${documentId}/chunks`)
}

export function deleteDocument(id) {
  return request.delete(`/documents/${id}`)
}

export function uploadDocument(knowledgeBaseId, file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post(`/knowledge-bases/${knowledgeBaseId}/documents`, formData)
}
