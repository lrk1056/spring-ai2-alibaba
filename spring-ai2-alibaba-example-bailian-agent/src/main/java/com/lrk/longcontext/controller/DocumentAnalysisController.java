package com.lrk.longcontext.controller;

import com.alibaba.cloud.ai.advisor.DashScopeDocumentAnalysisAdvisor;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import org.jsoup.Jsoup;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.SimpleApiKey;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 长上下文文档分析：通过 DashScopeDocumentAnalysisAdvisor 把文件上传到百炼，
 * 再使用 qwen-long 读取文档内容并回答问题。
 */
@RestController
@RequestMapping("/bailian/document")
public class DocumentAnalysisController {

    private static final String DEFAULT_PROMPT = "总结文本";

    private final ChatClient chatClient;

    public DocumentAnalysisController(@Qualifier("dashScopeChatModel") ChatModel chatModel,
                                      @Value("${spring.ai.dashscope.api-key}") String apiKey) {
        this.chatClient = ChatClient.builder(chatModel)
                .defaultAdvisors(new DashScopeDocumentAnalysisAdvisor(new SimpleApiKey(apiKey)))
                .build();
    }

    /**
     * 上传本地文件并分析，支持 PDF、Word、TXT 等百炼文档格式。
     *
     * @param file   待分析文件
     * @param prompt 分析要求，默认“总结文本”
     * @return qwen-long 生成的文本
     */
    @PostMapping(value = "/analyze", produces = "text/plain;charset=UTF-8")
    public String analyzeByUpload(@RequestParam("file") MultipartFile file,
                                  @RequestParam(value = "prompt", defaultValue = DEFAULT_PROMPT) String prompt) {
        return analyze(file.getResource(), prompt);
    }

    /**
     * 通过公网 URL 分析文档。
     *
     * @param url    文档地址
     * @param prompt 分析要求，默认“总结文本”
     * @return qwen-long 生成的文本
     */
    @GetMapping(value = "/analyze-url", produces = "text/plain;charset=UTF-8")
    public String analyzeByUrl(@RequestParam("url") String url,
                               @RequestParam(value = "prompt", defaultValue = DEFAULT_PROMPT) String prompt)
            throws IOException {
        return analyze(documentResource(url), prompt);
    }

    private String analyze(Resource resource, String prompt) {
        return this.chatClient.prompt()
                .advisors(advisor -> advisor.param(DashScopeDocumentAnalysisAdvisor.RESOURCE, resource))
                .user(prompt)
                .options(DashScopeChatOptions.builder().model("qwen-long"))
                .call()
                .content();
    }

    /**
     * 百炼文件上传只接受文档格式。HTML 网页先提取标题与正文，保存为临时 TXT；
     * PDF、DOCX、TXT 等文件 URL 则直接作为 Resource 上传。
     */
    private Resource documentResource(String url) throws IOException {
        String path = URI.create(url).getPath();
        String lower = path == null ? "" : path.toLowerCase();
        boolean html = lower.endsWith(".html") || lower.endsWith(".htm") || lower.endsWith("/");
        if (!html) {
            return UrlResource.from(url);
        }

        org.jsoup.nodes.Document page = Jsoup.connect(url)
                .timeout(20_000)
                .maxBodySize(2_000_000)
                .get();
        String text = "来源：" + url + "\n标题：" + page.title() + "\n\n" + page.body().text();

        Path tempFile = Files.createTempFile("course14-web-", ".txt");
        tempFile.toFile().deleteOnExit();
        Files.writeString(tempFile, text, StandardCharsets.UTF_8);
        return new FileSystemResource(tempFile);
    }
}
