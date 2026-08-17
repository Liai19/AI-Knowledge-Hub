package com.fitai.controller;

import com.fitai.common.ApiResponse;
import com.fitai.service.DocumentService;
import com.fitai.vo.DocumentChunkVO;
import com.fitai.vo.DocumentVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;

    @PostMapping("/knowledge-bases/{knowledgeBaseId}/documents")
    public ApiResponse<DocumentVO> upload(@PathVariable Long knowledgeBaseId,
                                          @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(documentService.upload(knowledgeBaseId, file));
    }

    @GetMapping("/knowledge-bases/{knowledgeBaseId}/documents")
    public ApiResponse<List<DocumentVO>> list(@PathVariable Long knowledgeBaseId) {
        return ApiResponse.ok(documentService.listByKnowledgeBase(knowledgeBaseId));
    }

    @GetMapping("/documents/{id}")
    public ApiResponse<DocumentVO> get(@PathVariable Long id) {
        return ApiResponse.ok(documentService.get(id));
    }

    @DeleteMapping("/documents/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        documentService.delete(id);
        return ApiResponse.ok();
    }

    @GetMapping("/documents/{documentId}/chunks")
    public ApiResponse<List<DocumentChunkVO>> chunks(@PathVariable Long documentId) {
        return ApiResponse.ok(documentService.chunks(documentId));
    }
}
