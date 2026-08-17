package com.fitai.parser;

import java.nio.file.Path;

/**
 * 统一文档解析接口：后续增加 DOCX 等格式只需新增实现类。
 */
public interface DocumentParser {

    /** 支持的文件类型标识，如 TXT / MD / PDF */
    String supportedType();

    ParsedDocument parse(Path file) throws Exception;
}
