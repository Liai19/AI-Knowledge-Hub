package com.fitai.service;

import com.fitai.config.UploadProperties;
import com.fitai.entity.Document;
import com.fitai.exception.BusinessException;
import com.fitai.exception.DocumentProcessException;
import com.fitai.mapper.DocumentChunkMapper;
import com.fitai.mapper.DocumentMapper;
import com.fitai.parser.DocumentParser;
import com.fitai.parser.ParsedDocument;
import com.fitai.security.SecurityUtils;
import com.fitai.vector.QdrantService;
import com.fitai.vo.DocumentChunkVO;
import com.fitai.vo.DocumentVO;
import com.fitai.vo.VectorStatsVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {

    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("pdf", "txt", "md", "markdown");

    private final DocumentMapper documentMapper;
    private final DocumentChunkMapper chunkMapper;
    private final KnowledgeBaseService knowledgeBaseService;
    private final FileStorageService fileStorageService;
    private final DocumentChunkService chunkService;
    private final UploadProperties uploadProperties;
    private final List<DocumentParser> parsers;
    private final QdrantService qdrantService;

    @Transactional
    public DocumentVO upload(Long knowledgeBaseId, MultipartFile file) {
        knowledgeBaseService.requireOwned(knowledgeBaseId);
        validateFile(file);

        String originalName = sanitizeFileName(file.getOriginalFilename());
        String extension = extensionOf(originalName);
        String storedName = UUID.randomUUID() + "." + extension;
        String filePath;
        try {
            filePath = fileStorageService.store(file, storedName);
        } catch (IOException e) {
            log.error("保存上传文件失败: name={}, error={}", originalName, e.getMessage());
            throw new BusinessException(50001, "文件保存失败，请稍后重试");
        }

        Document document = new Document();
        document.setKnowledgeBaseId(knowledgeBaseId);
        document.setOwnerId(SecurityUtils.requireCurrentUserId());
        document.setOriginalName(originalName);
        document.setStoredName(storedName);
        document.setFilePath(filePath);
        document.setFileType(extension.toUpperCase(Locale.ROOT));
        document.setFileSize(file.getSize());
        document.setStatus("PENDING");
        document.setChunkCount(0);
        documentMapper.insert(document);

        try {
            updateStatus(document.getId(), "PROCESSING", 0, null);
            Path storedFile = fileStorageService.resolve(storedName);
            ParsedDocument parsed = parse(storedFile, extension);
            int chunkCount = chunkService.buildChunks(document.getId(), knowledgeBaseId, parsed);
            updateStatus(document.getId(), "READY", chunkCount, null);
            log.info("文档处理成功: id={}, name={}, chunks={}", document.getId(), originalName, chunkCount);
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            log.error("文档处理失败: id={}, name={}, error={}", document.getId(), originalName, message);
            updateStatus(document.getId(), "FAILED", 0, truncate(message, 1000));
        }
        return toVO(documentMapper.findById(document.getId()));
    }

    public List<DocumentVO> listByKnowledgeBase(Long knowledgeBaseId) {
        knowledgeBaseService.requireOwned(knowledgeBaseId);
        return documentMapper.findByKnowledgeBaseId(knowledgeBaseId).stream()
                .map(this::toVO)
                .toList();
    }

    public DocumentVO get(Long id) {
        return toVO(requireOwnedDocument(id));
    }

    @Transactional
    public void delete(Long id) {
        Document document = requireOwnedDocument(id);
        // 顺序：Qdrant Points → MySQL Chunk → MySQL Document → 磁盘文件
        try {
            qdrantService.deleteByDocumentId(id);
        } catch (Exception e) {
            log.error("删除文档向量失败: documentId={}, error={}", id, e.getMessage());
            throw new BusinessException(50003, "删除文档向量失败: " + e.getMessage());
        }
        chunkMapper.deleteByDocumentId(id);
        documentMapper.deleteById(id);
        fileStorageService.delete(document.getStoredName());
        log.info("删除文档: id={}, name={}", id, document.getOriginalName());
    }

    /**
     * 供索引 / 搜索等服务使用：返回归属校验通过的文档。
     */
    public Document getOwned(Long id) {
        return requireOwnedDocument(id);
    }

    public List<DocumentChunkVO> chunks(Long documentId) {
        requireOwnedDocument(documentId);
        return chunkMapper.findByDocumentId(documentId).stream()
                .map(DocumentChunkVO::from)
                .toList();
    }

    private ParsedDocument parse(Path file, String extension) {
        DocumentParser parser = parsers.stream()
                .filter(p -> p.supportedType().equalsIgnoreCase(extension))
                .findFirst()
                .orElseThrow(() -> new BusinessException(40004, "不支持的文件类型"));
        try {
            return parser.parse(file);
        } catch (DocumentProcessException e) {
            throw e;
        } catch (Exception e) {
            throw new DocumentProcessException("文档解析失败: " + e.getMessage());
        }
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(40003, "文件为空");
        }
        long maxBytes = uploadProperties.getMaxSizeMb() * 1024L * 1024L;
        if (file.getSize() > maxBytes) {
            throw new BusinessException(41301, "文件过大，最大允许 " + uploadProperties.getMaxSizeMb() + "MB");
        }
        String originalName = sanitizeFileName(file.getOriginalFilename());
        if (originalName == null || !originalName.contains(".")) {
            throw new BusinessException(40004, "文件类型不支持");
        }
        String extension = extensionOf(originalName);
        if (!SUPPORTED_EXTENSIONS.contains(extension)) {
            throw new BusinessException(40004, "不支持的文件类型: " + extension);
        }
        if (!mimeMatches(extension, file.getContentType())) {
            throw new BusinessException(40004, "文件 MIME 类型与扩展名不符");
        }
        if ("pdf".equals(extension) && !hasPdfHeader(file)) {
            throw new BusinessException(40004, "PDF 文件内容无效（缺少 %PDF 文件头）");
        }
    }

    private boolean mimeMatches(String extension, String mime) {
        if (mime == null || mime.isBlank()) {
            return true;
        }
        return switch (extension) {
            case "pdf" -> mime.equalsIgnoreCase("application/pdf") || mime.equalsIgnoreCase("application/octet-stream");
            case "txt" -> mime.startsWith("text/") || mime.equalsIgnoreCase("application/octet-stream");
            case "md", "markdown" -> mime.startsWith("text/") || mime.contains("markdown")
                    || mime.equalsIgnoreCase("application/octet-stream");
            default -> false;
        };
    }

    private boolean hasPdfHeader(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            byte[] header = in.readNBytes(5);
            return header.length == 5 && "%PDF-".equals(new String(header, StandardCharsets.US_ASCII));
        } catch (IOException e) {
            return false;
        }
    }

    private String sanitizeFileName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String clean = Path.of(name).getFileName().toString();
        if (clean.equals(".") || clean.equals("..") || clean.contains("/") || clean.contains("\\")) {
            return null;
        }
        return clean;
    }

    private String extensionOf(String name) {
        return name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    private void updateStatus(Long id, String status, Integer chunkCount, String errorMessage) {
        Document update = new Document();
        update.setId(id);
        update.setStatus(status);
        update.setChunkCount(chunkCount);
        update.setErrorMessage(errorMessage);
        documentMapper.updateStatus(update);
    }

    private Document requireOwnedDocument(Long id) {
        Document document = documentMapper.findById(id);
        if (document == null) {
            throw new BusinessException(40403, "文档不存在");
        }
        if (!document.getOwnerId().equals(SecurityUtils.requireCurrentUserId())) {
            throw new BusinessException(40302, "无权访问该文档");
        }
        return document;
    }

    private String truncate(String message, int max) {
        if (message == null) {
            return null;
        }
        return message.length() <= max ? message : message.substring(0, max);
    }

    private DocumentVO toVO(Document document) {
        DocumentVO vo = DocumentVO.from(document);
        VectorStatsVO stats = chunkMapper.vectorStatsByDocumentId(document.getId());
        if (stats == null) {
            stats = new VectorStatsVO();
        }
        vo.setVectorStats(stats);
        return vo;
    }
}
