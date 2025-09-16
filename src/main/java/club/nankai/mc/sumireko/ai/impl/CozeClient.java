package club.nankai.mc.sumireko.ai.impl;

import club.nankai.mc.sumireko.SumirekoPlugin;
import club.nankai.mc.sumireko.ai.AIClient;
import club.nankai.mc.sumireko.ai.models.ChatMessage;
import club.nankai.mc.sumireko.ai.models.ChatResponse;
import com.coze.openapi.client.chat.CreateChatReq;
import com.coze.openapi.client.chat.model.ChatEvent;
import com.coze.openapi.client.chat.model.ChatEventType;
import com.coze.openapi.client.connversations.message.model.Message;
import com.coze.openapi.service.auth.TokenAuth;
import com.coze.openapi.service.service.CozeAPI;
import io.reactivex.Flowable;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Coze API client implementation using official SDK with streaming support
 * Based on the example provided by pyinglie
 */
public class CozeClient implements AIClient {

    private final SumirekoPlugin plugin;
    private final String botId;
    private final String apiToken;
    private final String baseUrl;
    private final String userId;
    private final Integer maxTokens;
    private final Double temperature;

    private final CozeAPI cozeAPI;
    private final ExecutorService executorService;

    public CozeClient(SumirekoPlugin plugin) {
        this.plugin = plugin;

        // Load configuration
        this.apiToken = plugin.getConfig().getString("ai.api.coze.token", "");
        this.botId = plugin.getConfig().getString("ai.api.coze.bot_id", "");
        this.baseUrl = plugin.getConfig().getString("ai.api.coze.base_url", "https://api.coze.cn");
        this.userId = plugin.getConfig().getString("ai.api.coze.user_id", "sumireko_minecraft_user");
        this.maxTokens = plugin.getConfig().getInt("ai.api.coze.max_tokens", 150);
        this.temperature = plugin.getConfig().getDouble("ai.api.coze.temperature", 0.7);
        int timeoutSeconds = plugin.getConfig().getInt("ai.timeout", 10);

        // Initialize executor service for async operations
        this.executorService = Executors.newCachedThreadPool(r -> {
            Thread thread = new Thread(r, "Sumireko-Coze-" + System.currentTimeMillis());
            thread.setDaemon(true);
            return thread;
        });

        // Initialize Coze API - following the provided example pattern
        TokenAuth authCli = new TokenAuth(apiToken);
        this.cozeAPI = new CozeAPI.Builder()
                .baseURL(baseUrl)
                .auth(authCli)
                .readTimeout(timeoutSeconds * 1000)
                .build();

        plugin.getLogger().info("Coze client initialized with bot ID: " + botId + " and user ID: " + userId);
    }

    @Override
    public CompletableFuture<ChatResponse> sendChatRequest(List<ChatMessage> messages) {
        return sendChatRequest(messages, maxTokens, temperature);
    }

    private CompletableFuture<ChatResponse> sendChatRequest(List<ChatMessage> messages, Integer maxTokens, Double temperature) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                // Convert our ChatMessage format to Coze Message format
                List<Message> cozeMessages = convertToCozeMessages(messages);

                // Generate unique user ID for this request
                String requestUserId = userId + "_" + System.currentTimeMillis();

                // Create chat request - following the provided example pattern
                CreateChatReq req = CreateChatReq.builder()
                        .botID(botId)
                        .userID(requestUserId)
                        .messages(cozeMessages)
                        .build();

                // Log request if debug enabled
                if (plugin.getConfig().getBoolean("debug.log_ai_requests", false)) {
                    plugin.getLogger().info("Sending Coze chat request with " + cozeMessages.size() + " messages for user: " + requestUserId);
                }

                // Use streaming response processing
                ChatResponse response = processStreamingResponse(req);

                // Log response if debug enabled
                if (plugin.getConfig().getBoolean("debug.log_ai_requests", false)) {
                    plugin.getLogger().info("Coze streaming response completed");
                }

                return response;

            } catch (Exception e) {
                plugin.getLogger().severe("Failed to send Coze chat request: " + e.getMessage());
                // plugin.WarningLog(e);

                // Return error response
                ChatResponse errorResponse = new ChatResponse();
                ChatResponse.Error error = new ChatResponse.Error();
                error.setMessage("Failed to communicate with Coze service: " + e.getMessage());
                error.setType("client_error");
                errorResponse.setError(error);
                return errorResponse;
            }
        }, executorService);
    }

    /**
     * Process streaming response from Coze API
     */
    private ChatResponse processStreamingResponse(CreateChatReq req) throws Exception {
        ChatResponse response = new ChatResponse();
        StringBuilder contentBuilder = new StringBuilder();
        AtomicReference<String> chatId = new AtomicReference<>();
        AtomicInteger tokenCount = new AtomicInteger(0);
        AtomicReference<Exception> errorRef = new AtomicReference<>();

        try {
            // Get streaming response
            Flowable<ChatEvent> stream = cozeAPI.chat().stream(req);

            // Process events synchronously
            stream.blockingForEach(event -> {
                try {
                    if (plugin.getConfig().getBoolean("debug.log_ai_requests", false)) {
                        plugin.getLogger().info("Received event: " + event.getEvent());
                    }

                    // Handle message delta events for real-time content
                    if (ChatEventType.CONVERSATION_MESSAGE_DELTA.equals(event.getEvent())) {
                        if (event.getMessage() != null && event.getMessage().getContent() != null) {
                            String deltaContent = event.getMessage().getContent();
                            contentBuilder.append(deltaContent);

                            if (plugin.getConfig().getBoolean("debug.log_ai_requests", false)) {
                                plugin.getLogger().info("Received delta content: " + deltaContent);
                            }
                        }
                    }

                    // Handle chat completion event
                    if (ChatEventType.CONVERSATION_CHAT_COMPLETED.equals(event.getEvent())) {
                        if (event.getChat() != null) {
                            chatId.set(event.getChat().getID());

                            if (event.getChat().getUsage() != null) {
                                tokenCount.set(event.getChat().getUsage().getTokenCount());

                                if (plugin.getConfig().getBoolean("debug.log_ai_requests", false)) {
                                    plugin.getLogger().info("Token usage: " + tokenCount.get());
                                }
                            }
                        }
                    }

                    // Handle error events
                    if (ChatEventType.ERROR.equals(event.getEvent())) {
                        String errorMessage;
                        errorMessage = ChatEventType.ERROR.toString();
                        errorRef.set(new Exception(errorMessage));
                    }

                } catch (Exception e) {
                    plugin.getLogger().severe("Error processing chat event: " + e.getMessage());
                    errorRef.set(e);
                }
            });

            // Check if any error occurred during streaming
            if (errorRef.get() != null) {
                throw errorRef.get();
            }

            // Build successful response
            response.setId(chatId.get() != null ? chatId.get() : "coze-stream-" + System.currentTimeMillis());
            response.setCreated(System.currentTimeMillis() / 1000);
            response.setModel("coze-bot-" + botId);

            // Create choices with the accumulated content
            List<ChatResponse.Choice> choices = new ArrayList<>();
            if (!contentBuilder.isEmpty()) {
                ChatResponse.Choice choice = new ChatResponse.Choice();
                choice.setIndex(0);
                choice.setFinishReason("stop");
                ChatMessage assistantMessage = new ChatMessage("assistant", contentBuilder.toString());
                choice.setMessage(assistantMessage);
                choices.add(choice);
            }
            response.setChoices(choices);

            // Set token usage
            if (tokenCount.get() > 0) {
                ChatResponse.Usage usage = new ChatResponse.Usage();
                usage.setTotalTokens(tokenCount.get());
                usage.setPromptTokens(0);
                usage.setCompletionTokens(tokenCount.get());
                response.setUsage(usage);
            }

            if (plugin.getConfig().getBoolean("debug.log_ai_requests", false)) {
                plugin.getLogger().info("Streaming response processed successfully. Content length: " + contentBuilder.length());
            }

        } catch (Exception e) {
            plugin.getLogger().severe("Error during streaming: " + e.getMessage());

            // Return error response
            ChatResponse.Error error = new ChatResponse.Error();
            error.setMessage("Streaming failed: " + e.getMessage());
            error.setType("stream_error");
            response.setError(error);
        }

        return response;
    }

    /**
     * Convert our ChatMessage format to Coze Message format
     */
    private List<Message> convertToCozeMessages(List<ChatMessage> messages) {
        List<Message> cozeMessages = new ArrayList<>();

        for (ChatMessage msg : messages) {
            if ("user".equals(msg.getRole())) {
                // Create user message using the Coze SDK method
                Message userMessage = Message.buildUserQuestionText(msg.getContent());
                cozeMessages.add(userMessage);
            }
            // Note: According to Coze SDK documentation, we typically only send user messages
            // The system prompt and conversation history are managed by the bot configuration
        }

        return cozeMessages;
    }

    @Override
    public CompletableFuture<Boolean> testConnection() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                // Create a simple test message
                List<ChatMessage> testMessages = Collections.singletonList(
                        new ChatMessage("user", "Hello, please respond with 'Connection test successful'.")
                );

                ChatResponse response = sendChatRequest(testMessages, 20, 0.1).get();

                if (response.hasError()) {
                    plugin.getLogger().warning("Coze connection test failed: " + response.getErrorMessage());
                    return false;
                } else {
                    String content = response.getContent();
                    boolean success = content != null && !content.trim().isEmpty();
                    plugin.getLogger().info("Coze connection test " + (success ? "successful" : "failed") +
                            ". Response: " + (content != null ? content.substring(0, Math.min(100, content.length())) : "null"));
                    return success;
                }
            } catch (Exception e) {
                plugin.getLogger().severe("Coze connection test error: " + e.getMessage());
                if (plugin.getConfig().getBoolean("debug.enabled", false)) {
                    StringWriter sw = new StringWriter();
                    PrintWriter pw = new PrintWriter(sw);
                    e.printStackTrace(pw);
                    plugin.getLogger().warning(sw.toString());
                }
                return false;
            }
        }, executorService);
    }

    @Override
    public void shutdown() {
        try {
            // Shutdown Coze API executor
            if (cozeAPI != null) {
                cozeAPI.shutdownExecutor();
            }

            if (executorService != null && !executorService.isShutdown()) {
                executorService.shutdown();
                plugin.getLogger().info("Coze client executor service shutdown");
            }
            plugin.getLogger().info("Coze client shutdown completed");
        } catch (Exception e) {
            plugin.getLogger().warning("Error during Coze client shutdown: " + e.getMessage());
        }
    }

    @Override
    public String getProviderName() {
        return "Coze";
    }

    /**
     * Validate Coze API configuration
     */
    public boolean isConfigValid() {
        if (apiToken == null || apiToken.trim().isEmpty() || "your-coze-api-token-here".equals(apiToken)) {
            plugin.getLogger().warning("Coze API token is not configured!");
            return false;
        }

        if (botId == null || botId.trim().isEmpty() || "your-bot-id-here".equals(botId)) {
            plugin.getLogger().warning("Coze Bot ID is not configured!");
            return false;
        }

        if (baseUrl == null || baseUrl.trim().isEmpty()) {
            plugin.getLogger().warning("Coze API base URL is not configured!");
            return false;
        }

        if (userId == null || userId.trim().isEmpty()) {
            plugin.getLogger().warning("Coze User ID is not configured!");
            return false;
        }

        return true;
    }

}