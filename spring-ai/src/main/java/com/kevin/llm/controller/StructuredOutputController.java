package com.kevin.llm.controller;


import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.kevin.llm.model.Book;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.converter.MapOutputConverter;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/structure")
public class StructuredOutputController implements InitializingBean {


    @Autowired
    @Qualifier("dashScopeChatModel")
    private ChatModel chatModel;

    private ChatClient chatClient;


    @RequestMapping("/call/string")
    public String callString() {
        PromptTemplate promptTemplate = PromptTemplate.builder().template("请帮我推荐几本java相关的书，输出格式：{format}").build();

       // Convert to Book object
        BeanOutputConverter<Book> converter = new BeanOutputConverter<Book>(Book.class);
        String resp = chatClient.prompt(promptTemplate.create(Map.of("format", converter.getFormat())))
              .call().chatResponse().getResult().getOutput().getText();

        Book book = converter.convert(resp);

        System.out.println(book.toString());

        return book.name() + " " + book.author() + " " + book.desc() + " " + book.price() + " " + book.publisher();
//      return chatClient.prompt(promptTemplate.create(Map.of("format", new BeanOutputConverter<>(Book.class).getFormat())))
//                .call()
//                .content();

    }


    @RequestMapping("/stream/string")
    public Flux<String> callStreamString(String message, HttpServletResponse response) {
        response.setCharacterEncoding("UTF-8");
        return chatClient.prompt(message).stream().content();
    }


    @RequestMapping("/convert")
    public String convert() {
        Book book = chatClient.prompt("请给我推荐几本心理学有关的书")
                .call().entity(Book.class);
        System.out.println(book.toString());
        return book.name() + " 、 " + book.author() + " 、 " + book.desc() + " 、 " + book.price() + " 、 " + book.publisher();
    }


    @RequestMapping("/convertList")
    public String convertList() {
        List<Book> book = chatClient.prompt("请给我推荐几本心理学有关的书")
                .call().entity(new ParameterizedTypeReference<List<Book>>() {
                });

        System.out.println(book.toString());
        return book.toString();
    }

    @RequestMapping("/convertMap")
    public String convertMap() {
        Map<String, Object> book = chatClient.prompt("请给我推荐几本心理学有关的书，书的内容包括书名、作者、价格、上市时间等信息，以书名作为key，书的信息作为value")
                .call().entity(new MapOutputConverter());

        System.out.println(book.toString());
        return book.toString();
    }

    @Override
    public void afterPropertiesSet() throws Exception {
        chatClient = ChatClient.builder(chatModel)
                // 实现 Logger 的 Advisor
                .defaultAdvisors(
                        new SimpleLoggerAdvisor()
                ).defaultSystem("请用英文回答问题")
                // 设置 ChatClient 中 ChatModel 的 Options 参数
                .defaultOptions(
                        DashScopeChatOptions.builder()
                                .temperature(0.7)
                                .build()
                )
                .build();
    }
}
