package com.fitai.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.fitai.common.ApiResponse;
import com.fitai.service.DocumentService;
import com.fitai.service.DocumentIndexService;
import com.fitai.vo.DocumentChunkVO;
import com.fitai.vo.DocumentVO;
import com.fitai.vo.IndexResultVO;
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
@Tag(name = "文档", description = "文档上传 / 解析 / Chunk 切分 / 向量索引")
public class DocumentController {

    private final DocumentService documentService;
    private final DocumentIndexService documentIndexService;

    @PostMapping("/knowledge-bases/{knowledgeBaseId}/documents")
    @Operation(summary = "上传文档", description = "multipart/form-data，支持 PDF / TXT / Markdown；同步解析并切分 Chunk")
    public ApiResponse<DocumentVO> upload(@PathVariable Long knowledgeBaseId,
                                          @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(documentService.upload(knowledgeBaseId, file));
    }

    @GetMapping("/knowledge-bases/{knowledgeBaseId}/documents")
    @Operation(summary = "知识库文档列表", description = "包含处理状态与向量索引统计")
    public ApiResponse<List<DocumentVO>> list(@PathVariable Long knowledgeBaseId) {
        return ApiResponse.ok(documentService.listByKnowledgeBase(knowledgeBaseId));
    }

    @GetMapping("/documents/{id}")
    @Operation(summary = "文档详情", description = "不存在返回 40403，非本人返回 40302")
    public ApiResponse<DocumentVO> get(@PathVariable Long id) {
        return ApiResponse.ok(documentService.get(id));
    }

    @DeleteMapping("/documents/{id}")
    @Operation(summary = "删除文档", description = "同步删除 Qdrant 向量、MySQL Chunk 与磁盘文件")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        documentService.delete(id);
        return ApiResponse.ok();
    }

    @PostMapping("/documents/{id}/index")
    @Operation(summary = "建立向量索引", description = "对未 INDEXED 的 Chunk 做 Embedding 并写入 Qdrant")
    public ApiResponse<IndexResultVO> index(@PathVariable Long id) {
        return ApiResponse.ok(documentIndexService.indexDocument(id));
    }

    @PostMapping("/documents/{id}/reindex")
    @Operation(summary = "重新索引", description = "删除旧向量后重新 Embedding 并 upsert")
    public ApiResponse<IndexResultVO> reindex(@PathVariable Long id) {
        return ApiResponse.ok(documentIndexService.reindexDocument(id));
    }

    @GetMapping("/documents/{documentId}/chunks")
    @Operation(summary = "查看文档 Chunk", description = "调试 / 演示用，返回按 chunk_index 排序的切片")
    public ApiResponse<List<DocumentChunkVO>> chunks(@PathVariable Long documentId) {
        return ApiResponse.ok(documentService.chunks(documentId));
    }
}
