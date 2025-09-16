package club.nankai.mc.sumireko.ai;

import club.nankai.mc.sumireko.ai.models.ChatMessage;
import club.nankai.mc.sumireko.ai.models.ChatResponse;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * AI Client interface for different providers
 */
public interface AIClient {

    /**
     * Send a chat completion request
     *
     * @param messages List of chat messages
     * @return CompletableFuture containing the response
     */
    CompletableFuture<ChatResponse> sendChatRequest(List<ChatMessage> messages);

    /**
     * Test the API connection
     *
     * @return CompletableFuture<Boolean> indicating if connection is successful
     */
    CompletableFuture<Boolean> testConnection();

    /**
     * Shutdown the client and cleanup resources
     */
    void shutdown();

    /**
     * Get the provider name
     */
    String getProviderName();
}