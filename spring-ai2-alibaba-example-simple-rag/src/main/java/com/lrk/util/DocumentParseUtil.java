package com.lrk.util;

import org.springframework.ai.document.Document;
import org.springframework.ai.document.DocumentReader;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.reader.markdown.config.MarkdownDocumentReaderConfig;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;

/**
 * 多格式文档解析：MD 走 MarkdownReader，PDF / DOCX / TXT 交给 Tika。
 */
@Component
public class DocumentParseUtil {

    /**
     * 按扩展名选择 DocumentReader。
     *
     * @param resource classpath 或文件系统资源
     * @return 解析后的原始文档
     */
    public List<Document> parse(Resource resource) {
        String filename = resource.getFilename();
        if (!StringUtils.hasText(filename)) {
            throw new IllegalArgumentException("文档缺少文件名：" + resource.getDescription());
        }
        String suffix = StringUtils.getFilenameExtension(filename);
        if (!StringUtils.hasText(suffix)) {
            throw new IllegalArgumentException("文档缺少扩展名：" + filename);
        }

        String type = suffix.toLowerCase(Locale.ROOT);
        DocumentReader reader = switch (type) {
            case "md", "markdown" -> new MarkdownDocumentReader(resource, MarkdownDocumentReaderConfig.defaultConfig());
            case "pdf", "doc", "docx", "txt", "text" -> new TikaDocumentReader(resource);
            default -> throw new IllegalArgumentException("不支持的文件格式：" + filename);
        };
        return reader.get();
    }
}
