package com.vivek.SpringEcom.service;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ChatBotService {

    private final ResourceLoader resourceLoader;
    private final PgVectorStore vectorStore;
    private final ChatClient chatClient;
    private final ChatOrderContextService chatOrderContextService;

    public ChatBotService(ResourceLoader resourceLoader,
                          PgVectorStore vectorStore,
                          ChatClient chatClient,
                          ChatOrderContextService chatOrderContextService) {
        this.resourceLoader = resourceLoader;
        this.vectorStore = vectorStore;
        this.chatClient = chatClient;
        this.chatOrderContextService = chatOrderContextService;
    }

    /**
     * @param userQuery  what the customer typed
     * @param userEmail  email of the logged-in account, taken from the verified JWT by the controller
     * @param admin      true when the logged-in account is an admin
     */
    public String getBotResponse(String userQuery, String userEmail, boolean admin) {


//    private String fetchSemanticContext(String userQuery) {
//
//        List<Document> documents = vectorStore.similaritySearch(
//                SearchRequest.builder()
//                        .query(userQuery)
//                        .topK(5)
//                        .similarityThreshold(0.7f)
//                        .build()
//        );
//        StringBuilder context = new StringBuilder();
//        for (Document document : documents) {
//            context.append(document.getFormattedContent()).append("\n");
//        }
//        return context.toString();
//    }


        try {
            String promptStringTemplate = resourceLoader
                    .getResource("classpath:prompts/chatbot-rag-prompt.st")
                    .getContentAsString(StandardCharsets.UTF_8);

            // product information (vector search)
            String context = fetchSemanticContext(userQuery);

            // order information (database, only what this logged-in user is allowed to see)
            String orderContext = chatOrderContextService.buildOrderContext(userQuery, userEmail, admin);
            if (orderContext.isBlank()) {
                orderContext = "No order information was requested in this message.";
            }

            Map<String, Object> variables = new HashMap<>();
            variables.put("userQuery", userQuery);
            variables.put("context", context);
            variables.put("orderContext", orderContext);

            PromptTemplate promptTemplate = PromptTemplate.builder()
                    .template(promptStringTemplate)
                    .variables(variables)
                    .build();

            return chatClient.prompt(promptTemplate.create()).call().content();

        } catch (IOException e) {
            return "Bot Failed " + e.getMessage();
        }
    }

    private String fetchSemanticContext(String userQuery) {

        List<Document> documents = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(userQuery)
                        .topK(5)
                        .similarityThreshold(0.5)
                        .build()
        );
        StringBuilder context = new StringBuilder();
        for (Document document : documents) {
            context.append(document.getFormattedContent()).append("\n");
        }
        return context.toString();
    }
}