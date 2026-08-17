package com.fitai.chunk;

import com.fitai.config.ChunkProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 基础 Chunk 策略：按句子边界切分，避免在句子中间硬截断；
 * 支持 chunkSize / chunkOverlap 配置，超长句子按字符硬切兜底。
 */
@Component
@RequiredArgsConstructor
public class SentenceAwareChunkStrategy implements ChunkStrategy {

    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[。！？!?；;])");

    private final ChunkProperties properties;

    @PostConstruct
    void validate() {
        if (properties.getOverlap() >= properties.getSize()) {
            throw new IllegalStateException("app.chunk.overlap 必须小于 app.chunk.size");
        }
    }

    @Override
    public List<String> split(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim();
        List<String> sentences = tokenizeSentences(normalized);
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (String sentence : sentences) {
            if (sentence.isBlank()) {
                continue;
            }
            if (current.isEmpty()) {
                current.append(sentence);
            } else if (current.length() + sentence.length() <= properties.getSize()) {
                current.append(sentence);
            } else {
                chunks.add(current.toString().trim());
                current.setLength(0);
                current.append(overlapTail(chunks.get(chunks.size() - 1)));
                if (sentence.length() > properties.getSize()) {
                    chunks.addAll(hardSplit(sentence));
                } else {
                    current.append(sentence);
                }
            }
        }
        if (!current.isEmpty()) {
            chunks.add(current.toString().trim());
        }
        return chunks.stream().filter(c -> !c.isBlank()).distinct().toList();
    }

    private List<String> tokenizeSentences(String text) {
        List<String> sentences = new ArrayList<>();
        for (String line : text.split("\\n")) {
            for (String part : SENTENCE_END.split(line)) {
                if (!part.isBlank()) {
                    sentences.add(part.trim() + "\n");
                }
            }
        }
        return sentences;
    }

    private String overlapTail(String chunk) {
        int overlap = properties.getOverlap();
        return chunk.length() > overlap ? chunk.substring(chunk.length() - overlap) : "";
    }

    private List<String> hardSplit(String sentence) {
        List<String> parts = new ArrayList<>();
        int size = properties.getSize();
        for (int i = 0; i < sentence.length(); i += size) {
            parts.add(sentence.substring(i, Math.min(i + size, sentence.length())));
        }
        return parts;
    }
}
