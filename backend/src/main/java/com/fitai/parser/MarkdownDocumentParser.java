package com.fitai.parser;

import com.fitai.exception.DocumentProcessException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@Component
public class MarkdownDocumentParser implements DocumentParser {

    @Override
    public String supportedType() {
        return "MD";
    }

    @Override
    public ParsedDocument parse(Path file) throws Exception {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        if (text.isBlank()) {
            throw new DocumentProcessException("Markdown 文件内容为空");
        }
        // 保留标题与结构，不做破坏性清洗
        return new ParsedDocument(List.of(new ParsedPage(null, text)));
    }
}
