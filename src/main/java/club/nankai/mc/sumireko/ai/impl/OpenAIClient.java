package club.nankai.mc.sumireko.ai.impl;

import club.nankai.mc.sumireko.SumirekoPlugin;
import club.nankai.mc.sumireko.ai.AIClient;
import club.nankai.mc.sumireko.ai.models.ChatMessage;
import club.nankai.mc.sumireko.ai.models.ChatRequest;
import club.nankai.mc.sumireko.ai.models.ChatResponse;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * OpenAI API client implementation
 */
public class OpenAIClient implements AIClient {

    private final SumirekoPlugin plugin;
    private final String apiUrl;
    private final String apiKey;
    private final String model;
    private final Integer defaultMaxTokens;
    private final Double defaultTemperature;

    private final CloseableHttpClient httpClient;
    private final Gson gson;
    private final ExecutorService executorService;

    public OpenAIClient(SumirekoPlugin plugin) {
        this.plugin = plugin;

        // Load configuration
        this.apiUrl = plugin.getConfig().getString("ai.api.openai.url", "https://api.openai.com/v1/chat/completions");
        this.apiKey = plugin.getConfig().getString("ai.api.openai.key", "");
        this.model = plugin.getConfig().getString("ai.api.openai.model", "gpt-3.5-turbo");
        this.defaultMaxTokens = plugin.getConfig().getInt("ai.api.openai.max_tokens", 150);
        this.defaultTemperature = plugin.getConfig().getDouble("ai.api.openai.temperature", 0.7);
        int timeoutSeconds = plugin.getConfig().getInt("ai.timeout", 10);

        // Initialize HTTP client with timeout
        RequestConfig requestConfig = RequestConfig.custom().setConnectionRequestTimeout(timeoutSeconds * 1000).setConnectTimeout(timeoutSeconds * 1000).setSocketTimeout(timeoutSeconds * 1000).build();

        this.httpClient = HttpClients.custom().setDefaultRequestConfig(requestConfig).build();

        // Initialize Gson
        this.gson = new GsonBuilder().setPrettyPrinting().create();

        // Initialize executor service for async operations
        this.executorService = Executors.newCachedThreadPool(r -> {
            Thread thread = new Thread(r, "Sumireko-HTTP-" + System.currentTimeMillis());
            thread.setDaemon(true);
            return thread;
        });

        plugin.getLogger().info("OpenAI client initialized with model: " + model);
    }

    @Override
    public CompletableFuture<ChatResponse> sendChatRequest(List<ChatMessage> messages) {
        return sendChatRequest(messages, defaultMaxTokens, defaultTemperature);
    }

    private CompletableFuture<ChatResponse> sendChatRequest(List<ChatMessage> messages, Integer maxTokens, Double temperature) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                // Create request
                ChatRequest request = new ChatRequest(model, messages);
                request.setMaxTokens(maxTokens);
                request.setTemperature(temperature);
                request.setStream(false);

                // Log request if debug enabled
                if (plugin.getConfig().getBoolean("debug.log_ai_requests", false)) {
                    plugin.getLogger().info("Sending AI request: " + gson.toJson(request));
                }

                // Send HTTP request
                HttpPost httpPost = new HttpPost(apiUrl);
                httpPost.setHeader("Content-Type", "application/json");
                httpPost.setHeader("Authorization", "Bearer " + apiKey);

                String jsonRequest = gson.toJson(request);
                httpPost.setEntity(new StringEntity(jsonRequest, StandardCharsets.UTF_8));

                HttpResponse httpResponse = httpClient.execute(httpPost);
                HttpEntity entity = httpResponse.getEntity();

                if (entity != null) {
                    String responseBody = EntityUtils.toString(entity, StandardCharsets.UTF_8);

                    // Log response if debug enabled
                    if (plugin.getConfig().getBoolean("debug.log_ai_requests", false)) {
                        plugin.getLogger().info("AI response: " + responseBody);
                    }

                    ChatResponse response = gson.fromJson(responseBody, ChatResponse.class);

                    // Check for API errors
                    if (response.hasError()) {
                        plugin.getLogger().warning("AI API Error: " + response.getErrorMessage());
                    }

                    return response;
                } else {
                    throw new IOException("Empty response from AI API");
                }

            } catch (Exception e) {
                plugin.getLogger().severe("Failed to send AI request: " + e.getMessage());
                // plugin.WarningLog(e);

                // Return error response
                ChatResponse errorResponse = new ChatResponse();
                ChatResponse.Error error = new ChatResponse.Error();
                error.setMessage("Failed to communicate with AI service: " + e.getMessage());
                error.setType("client_error");
                errorResponse.setError(error);
                return errorResponse;
            }
        }, executorService);
    }

    @Override
    public CompletableFuture<Boolean> testConnection() {
        List<ChatMessage> testMessages = Arrays.asList(ChatMessage.system("You are a helpful assistant."), ChatMessage.user("Hello, please respond with 'Connection test successful'."));

        return sendChatRequest(testMessages, 20, 0.1).thenApply(response -> {
            if (response.hasError()) {
                plugin.getLogger().warning("AI connection test failed: " + response.getErrorMessage());
                return false;
            } else {
                String content = response.getContent();
                boolean success = content != null && content.toLowerCase().contains("connection");
                plugin.getLogger().info("AI connection test " + (success ? "successful" : "failed"));
                return success;
            }
        }).exceptionally(throwable -> {
            plugin.getLogger().severe("AI connection test error: " + throwable.getMessage());
            return false;
        });
    }

    @Override
    public void shutdown() {
        try {
            if (executorService != null && !executorService.isShutdown()) {
                executorService.shutdown();
            }
            if (httpClient != null) {
                httpClient.close();
            }
            plugin.getLogger().info("OpenAI client shutdown completed");
        } catch (IOException e) {
            plugin.getLogger().warning("Error during OpenAI client shutdown: " + e.getMessage());
        }
    }

    @Override
    public String getProviderName() {
        return "OpenAI";
    }

    /**
     * Validate API configuration
     */
    public boolean isConfigValid() {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            plugin.getLogger().warning("OpenAI API key is not configured!");
            return false;
        }

        if (apiUrl == null || apiUrl.trim().isEmpty()) {
            plugin.getLogger().warning("OpenAI API URL is not configured!");
            return false;
        }

        if (model == null || model.trim().isEmpty()) {
            plugin.getLogger().warning("OpenAI model is not configured!");
            return false;
        }

        return true;
    }
}