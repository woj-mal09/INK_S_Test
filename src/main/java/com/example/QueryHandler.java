package com.example;

import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.loader.FileSystemDocumentLoader;
import dev.langchain4j.data.document.parser.TextDocumentParser;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import dev.langchain4j.model.ollama.OllamaEmbeddingModel;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import dev.langchain4j.data.message.AiMessage;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;


public class QueryHandler {

    // 1. Model Definition

    private static final ChatModel chatModel = OllamaChatModel.builder()
            .baseUrl("http://localhost:11434")
            .modelName("llama3.1")
            .timeout(Duration.ofMinutes(5))
            .build();

    private static final EmbeddingModel embeddingModel = OllamaEmbeddingModel.builder()
            .baseUrl("http://localhost:11434")
            .modelName("nomic-embed-text")
            .timeout(Duration.ofMinutes(5))
            .build();

    private static final EmbeddingStore<TextSegment> embeddingStore = new InMemoryEmbeddingStore<>();


    // 2. RAG Document Ingestion

    private static void ingestDocuments() {
        try {
            Path docsPath = Paths.get(QueryHandler.class.getResource("/documents").toURI());
            System.out.println("Loading documents from: " + docsPath);

            List<Document> documents = FileSystemDocumentLoader.loadDocuments(docsPath, new TextDocumentParser());

            DocumentSplitter splitter = DocumentSplitters.recursive(300, 0);

            EmbeddingStoreIngestor ingestor = EmbeddingStoreIngestor.builder()
                    .documentSplitter(splitter)
                    .embeddingModel(embeddingModel)
                    .embeddingStore(embeddingStore)
                    .build();

            ingestor.ingest(documents);
            System.out.println("Documents successfully ingested!");

        } catch (URISyntaxException e) {
            throw new RuntimeException("Could not find /documents folder in resources", e);
        }
    }


    // 3. Agent A

    interface TechnicalAgent {
        @SystemMessage("""
                You are a Technical Support AI Specialist. You answer questions using a small set of local technical documents.
                Answers must be backed by factual information from documentation.
                If the information is not found in your docs, respond with:
                "I do not have that information in my documentation."
                Do not guess or make assumptions.
                """)
        String chat(@UserMessage String message);
    }

    private static TechnicalAgent createTechnicalAgent(ChatMemory memory) {
        ContentRetriever retriever = EmbeddingStoreContentRetriever.builder()
                .embeddingStore(embeddingStore)
                .embeddingModel(embeddingModel)
                .maxResults(3)
                .minScore(0.6)
                .build();

        return AiServices.builder(TechnicalAgent.class)
                .chatModel(chatModel)
                .chatMemory(memory)
                .contentRetriever(retriever)
                .build();
    }


    // 4. Agent B

    static class BillingTools {

        @Tool("Opens a support case for a refund. Ask for email and reason first.")
        String openRefundCase(String email, String reason) {
            String caseId = "CASE-" + (int) (Math.random() * 10000);
            System.out.println("[Tool] Open refund case: " + caseId + " for " + email);
            return "Refund case " + caseId + " opened for " + email +
                    ". Please complete the refund form here: https://example.com/refund?case=" + caseId;
        }

        @Tool("Confirms user's subscription plan, price, and next billing date.")
        String getPlanDetails(String email) {
            Map<String, String> plans = new HashMap<>();
            plans.put("user1@example.com", "Pro Plan — $49/month — Next bill: 2025-11-15");
            plans.put("user2@example.com", "Enterprise Plan — $299/month — Next bill: 2025-11-20");

            return plans.getOrDefault(email.toLowerCase(),
                    "No plan found for " + email + ". Please check the email and try again.");
        }

        @Tool("Explains refund policy and standard timelines.")
        String getRefundPolicy() {
            return """
                    Refund Policy:
                    1️. Subscriptions refundable within 7 days of purchase.
                    2️. One-time purchases are final.
                    3️. Refunds processed in 5–10 business days.
                    """;
        }
    }

    interface BillingAgent {
        @SystemMessage("""
                You are a Billing Support Specialist. You help customers with
                refunds, billing, plan details, and account-related questions.
                Always request missing details (like email or reason) before
                using a tool. Do not ask again if already provided.
                """)
        String chat(@UserMessage String message);
    }

    private static BillingAgent createBillingAgent(ChatMemory memory) {
        return AiServices.builder(BillingAgent.class)
                .chatModel(chatModel)
                .tools(new BillingTools())
                .chatMemory(memory)
                .build();
    }


    // 5. Router

    enum AgentType {
        TECHNICAL, BILLING, FALLBACK
    }

    interface RouterAgent {
        @SystemMessage("""
                You are a routing AI.
                Classify the user's message as one of:
                - TECHNICAL → For dishwasher technical details, troubleshooting, or docs questions.
                - BILLING → For payment, refund, plan, invoice, or account questions.
                - FALLBACK → For greetings or unrelated queries.
                
                Respond with only one of: TECHNICAL, BILLING, or FALLBACK.
                """)
        AgentType route(@UserMessage String input);
    }

    private static final RouterAgent router = AiServices.builder(RouterAgent.class)
            .chatModel(chatModel)
            .build();


    // 6. Main Loop

    public static void main(String[] args) {
        ingestDocuments();

        ChatMemory memory = MessageWindowChatMemory.withMaxMessages(30);

        TechnicalAgent techAgent = createTechnicalAgent(memory);
        BillingAgent billingAgent = createBillingAgent(memory);

        System.out.println("Agents ready. Using model: llama3.1");
        System.out.println("Ask: 'My dishwasher is not draining. What do I do?' or 'Can I get a refund?'");
        System.out.println("Type 'exit' to quit.");

        try (Scanner scanner = new Scanner(System.in)) {
            while (true) {
                System.out.print("\nUser: ");
                String input = scanner.nextLine();
                if ("exit".equalsIgnoreCase(input)) break;

                AgentType type = router.route(input);
                String reply;

                switch (type) {
                    case TECHNICAL -> {
                        System.out.println("Routing to Technical Agent");
                        reply = techAgent.chat(input);
                    }
                    case BILLING -> {
                        System.out.println("Routing to Billing Agent");
                        reply = billingAgent.chat(input);
                    }
                    default -> {
                        System.out.println("Fallback Response");
                        reply = "I can assist only with technical or billing topics.";
                        memory.add(dev.langchain4j.data.message.UserMessage.userMessage(input));
                        memory.add(AiMessage.from(reply));
                    }
                }

                System.out.println("Agent: " + reply);
            }
        }
    }
}
