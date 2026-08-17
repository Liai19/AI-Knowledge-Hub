package com.fitai.parser;

/**
 * 解析结果中的一页文本。TXT / Markdown 无页码概念时 pageNumber 为 null。
 */
public record ParsedPage(Integer pageNumber, String content) {
}
