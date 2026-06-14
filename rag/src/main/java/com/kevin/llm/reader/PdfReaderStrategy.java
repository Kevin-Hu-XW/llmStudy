package com.kevin.llm.reader;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.ExtractedTextFormatter;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.util.List;

@Service
public class PdfReaderStrategy implements DocumentReaderStrategy {

    private static final Logger log = LoggerFactory.getLogger(PdfReaderStrategy.class);

    @Override
    public boolean supports(File file) {

        String name = file.getName().toLowerCase();
        return name.endsWith(".pdf");
    }

    @Override
    public List<Document> read(File file) throws IOException {
        Resource resource = new FileSystemResource(file);

        // 读取配置
        PdfDocumentReaderConfig config = PdfDocumentReaderConfig.builder()
//                .withPageTopMargin(50)         // 忽略顶部50个单位的页眉
//                .withPageBottomMargin(50)      // 忽略底部50个单位的页脚
//                .withPagesPerDocument(1)       // 每一页作为一个 Document
//                .withPageExtractedTextFormatter(new ExtractedTextFormatter.Builder()
//                        .withNumberOfTopTextLinesToDelete(0) // 每页再额外删掉前0行
//                        .build())
                .build();

        try {
            // 优先使用 ParagraphPdfDocumentReader（按 TOC 段落切分）
            PagePdfDocumentReader pdfReader = new PagePdfDocumentReader(resource, config);
            return pdfReader.read();
        } catch (IllegalArgumentException e) {
            // PDF 没有 TOC 时降级为 PagePdfDocumentReader（按页切分）
            log.warn("PDF [{}] 没有文档大纲(TOC)，降级使用 PagePdfDocumentReader 按页读取", file.getName());
            PagePdfDocumentReader pageReader = new PagePdfDocumentReader(resource, config);
            return pageReader.read();
        }
    }
}
