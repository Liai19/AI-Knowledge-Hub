package com.fitai.parser;

import com.fitai.exception.DocumentProcessException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@Component
public class TxtDocumentParser implements DocumentParser {

    @Override
    public String supportedType() {
        return "TXT";
    }

    @Override
    public ParsedDocument parse(Path file) throws Exception {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        if (text.isBlank()) {
            throw new DocumentProcessException("TXT 文件内容为空");
        }
        return new ParsedDocument(List.of(new ParsedPage(null, text)));
    }
}
