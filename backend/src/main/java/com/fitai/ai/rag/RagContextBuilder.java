package com.fitai.ai.rag;

import com.fitai.vo.VectorSearchResultVO;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 把 Top K 检索结果格式化为 Prompt 上下文，限制 Chunk 数与总字符数。
 */
@Component
public class RagContextBuilder {

    public String build(List<VectorSearchResultVO> results, int maxChunks, int maxChars) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(results.size(), maxChunks); i++) {
            VectorSearchResultVO result = results.get(i);
            String page = result.getPageNumber() == null ? "-" : String.valueOf(result.getPageNumber());
            String block = "[%d]\n文档：%s\n页码：%s\n内容：\n%s\n\n"
                    .formatted(i + 1, safe(result.getDocumentName()), page, safe(result.getContent()));
            if (sb.length() + block.length() > maxChars) {
                break;
            }
            sb.append(block);
        }
        return sb.toString();
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
