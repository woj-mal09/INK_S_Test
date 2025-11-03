# QueryHandler – LangChain4j Multi-Agent Support System

## Overview
This Java application demonstrates how to build a **multi-agent AI support system** using [LangChain4j](https://github.com/langchain4j/langchain4j) and **Ollama** models.  
It combines **Retrieval-Augmented Generation (RAG)** for technical queries and **tool-based AI agents** for billing assistance — all orchestrated through a message **router**.

---

## Features

- **Technical Support Agent** – Answers product-related questions based on local documentation using RAG.  
- **Billing Support Agent** – Handles refund requests, plan details, and policy inquiries using callable tools.  
- **Router Agent** – Classifies user queries into *Technical*, *Billing*, or *Fallback* categories.  
- **Document Ingestion** – Loads and embeds text files from a `/documents` resource folder into memory for retrieval.  
- **Chat Memory** – Maintains multi-turn conversation context using `MessageWindowChatMemory`.

---



## Requirements

- **Java 17+**
- **Ollama** running locally with:
  - `llama3.1` for chat
  - `nomic-embed-text` for embeddings
- **LangChain4j**



---

## How It Works

1. **Model Setup**  
   The app initializes `OllamaChatModel` and `OllamaEmbeddingModel` to communicate with locally hosted Ollama models.

2. **Document Ingestion (RAG)**  
   - Loads all `.txt` files from `/resources/documents`.
   - Splits them into small text segments (≈300 tokens).
   - Creates embeddings and stores them in-memory for retrieval.

3. **Agents**
   - **TechnicalAgent**: Uses RAG to answer technical questions strictly from available docs.  
   - **BillingAgent**: Uses defined Java methods annotated with `@Tool` to perform billing-related actions.  
   - **RouterAgent**: Decides which agent should handle the query and offers a fallback in fringe cases.

4. **Main Loop**  
   - User inputs a question.
   - Router determines query type.
   - Corresponding agent generates a response.
   - The app prints the AI’s answer.

---

## Running the Application

1. Start **Ollama** locally with **llama3.1** and **nomic-embed-text** models:
   ```bash
   ollama serve
   ```
2. Build and run the Java app:
   ```bash
   mvn clean compile exec:java -Dexec.mainClass="com.example.QueryHandler"
   ```
3. Type your questions directly into the terminal.



