package com.fitai.parser;

import com.fitai.exception.DocumentProcessException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Component
public class PdfDocumentParser implements DocumentParser {

    @Override
    public String supportedType() {
        return "PDF";
    }

    @Override
    public ParsedDocument parse(Path file) throws Exception {
        try (PDDocument document = PDDocument.load(file.toFile())) {
            if (document.isEncrypted()) {
                throw new DocumentProcessException("PDF 已加密，无法解析文本");
            }
            List<ParsedPage> pages = new ArrayList<>();
            for (int i = 1; i <= document.getNumberOfPages(); i++) {
                PDFTextStripper stripper = new PDFTextStripper();
                stripper.setStartPage(i);
                stripper.setEndPage(i);
                String text = stripper.getText(document);
                if (text != null && !text.isBlank()) {
                    pages.add(new ParsedPage(i, text));
                }
            }
            if (pages.isEmpty()) {
                throw new DocumentProcessException("未能从 PDF 中提取到可解析文本");
            }
            return new ParsedDocument(pages);
        } catch (DocumentProcessException e) {
            throw e;
        } catch (Exception e) {
            throw new DocumentProcessException("PDF 解析失败: " + e.getMessage());
        }
    }
}
