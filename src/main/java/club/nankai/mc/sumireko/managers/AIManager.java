package club.nankai.mc.sumireko.managers;

import club.nankai.mc.sumireko.SumirekoPlugin;
import club.nankai.mc.sumireko.ai.AIClient;
import club.nankai.mc.sumireko.ai.impl.CozeClient;
import club.nankai.mc.sumireko.ai.impl.OpenAIClient;
import club.nankai.mc.sumireko.ai.models.ChatMessage;
import club.nankai.mc.sumireko.ai.models.ChatResponse;
import club.nankai.mc.sumireko.data.Region;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Central AI management class
 */
public class AIManager {

    private final SumirekoPlugin plugin;
    private AIClient aiClient;

    public AIManager(SumirekoPlugin plugin) {
        this.plugin = plugin;
        initializeAIClient();
    }

    private void initializeAIClient() {
        String provider = plugin.getConfig().getString("ai.provider", "openai").toLowerCase();

        switch (provider) {
            case "openai":
                this.aiClient = new OpenAIClient(plugin);
                break;
            case "coze":
                this.aiClient = new CozeClient(plugin);
                break;
            case "claude":
                // TODO: Implement Claude client
                plugin.getLogger().warning("Claude provider not yet implemented, falling back to OpenAI");
                this.aiClient = new OpenAIClient(plugin);
                break;
            case "custom":
                // TODO: Implement custom provider
                plugin.getLogger().warning("Custom provider not yet implemented, falling back to OpenAI");
                this.aiClient = new OpenAIClient(plugin);
                break;
            default:
                plugin.getLogger().warning("Unknown AI provider: " + provider + ", using OpenAI");
                this.aiClient = new OpenAIClient(plugin);
                break;
        }

        plugin.getLogger().info("AI Manager initialized with provider: " + aiClient.getProviderName());
    }

    /**
     * Send welcome message to player when they join the server
     */
    public void sendWelcomeMessage(Player player) {
        String welcomePrompt = plugin.getConfig().getString("ai.prompts.welcome",
                "欢迎 {player} 进入服务器！请为这位新玩家提供友好的欢迎和简短的游戏建议。");

        String prompt = welcomePrompt.replace("{player}", player.getName());

        List<ChatMessage> messages = Arrays.asList(
                ChatMessage.system("你是一个友好的 Minecraft 服务器助手，请用中文回复。"),
                ChatMessage.user(prompt)
        );

        sendAIRequest(messages, player, true, "欢迎消息");
    }

    /**
     * Send region enter message to player
     */
    public void sendRegionMessage(Player player, String regionName, String question) {
        String regionPrompt = plugin.getConfig().getString("ai.prompts.region_enter",
                "玩家 {player} 进入了区域 {region}。{question}");

        String prompt = regionPrompt
                .replace("{player}", player.getName())
                .replace("{region}", regionName)
                .replace("{question}", question);

        List<ChatMessage> messages = Arrays.asList(
                ChatMessage.system("你是一个 Minecraft 区域向导，请用中文为玩家介绍当前区域。回复要简洁有趣。"),
                ChatMessage.user(prompt)
        );

        sendAIRequest(messages, player, true, "区域消息");
    }

    /**
     * Process chat message and send to AI
     */
    public void processChatMessage(Player player, String message, boolean isPublic) {
        List<ChatMessage> messages = Arrays.asList(
                ChatMessage.system("你是南姬，一个友好可爱的 Minecraft 服务器助手。请用中文回复，保持简洁友好的语调。"),
                ChatMessage.user(message, player.getName())
        );

        sendAIRequest(messages, player, !isPublic, "聊天回复");
    }

    /**
     * Process camera screenshot request and send to AI
     */
    public void processCameraRequest(Player player, String prompt, Region region) {
        List<ChatMessage> messages = Arrays.asList(
                ChatMessage.system("你是一个专业的摄影向导和区域解说员。请用中文为玩家的拍摄提供有趣的区域介绍和摄影建议，保持简洁生动。"),
                ChatMessage.user(prompt, player.getName())
        );

        sendAIRequest(messages, player, true, "相机拍摄");
    }

    /**
     * Send AI request and handle response
     */
    private void sendAIRequest(List<ChatMessage> messages, Player player, boolean privateMessage, String requestType) {
        // Show thinking message
        String thinkingMessage = ChatColor.translateAlternateColorCodes('&',
                plugin.getConfig().getString("chat.messages.ai_thinking", "&7[Sumireko] AI正在思考中..."));

        if (privateMessage) {
            player.sendMessage(thinkingMessage);
        } else {
            plugin.getServer().broadcastMessage(thinkingMessage);
        }

        // Send async AI request
        aiClient.sendChatRequest(messages)
                .whenComplete((response, throwable) -> {
                    // Run on main thread to send messages
                    new BukkitRunnable() {
                        @Override
                        public void run() {
                            handleAIResponse(response, throwable, player, privateMessage, requestType);
                        }
                    }.runTask(plugin);
                });
    }

    /**
     * Handle AI response
     */
    private void handleAIResponse(ChatResponse response, Throwable throwable, Player player, boolean privateMessage, String requestType) {
        if (throwable != null) {
            plugin.getLogger().severe("AI request failed (" + requestType + "): " + throwable.getMessage());
            sendErrorMessage(player, privateMessage);
            return;
        }

        if (response.hasError()) {
            plugin.getLogger().warning("AI API error (" + requestType + "): " + response.getErrorMessage());
            sendErrorMessage(player, privateMessage);
            return;
        }

        String content = response.getContent();
        if (content == null || content.trim().isEmpty()) {
            plugin.getLogger().warning("Empty AI response (" + requestType + ")");
            sendErrorMessage(player, privateMessage);
            return;
        }

        // Format and send the AI response
        String providerTag = getProviderTag();
        String prefix = requestType.equals("相机拍摄") ? "&b[📷 " + providerTag + "] " : "&b[" + providerTag + "] ";
        String formattedMessage = ChatColor.translateAlternateColorCodes('&',
                prefix + "&f" + content.trim());

        if (privateMessage) {
            player.sendMessage(formattedMessage);
        } else {
            plugin.getServer().broadcastMessage(formattedMessage);
        }

        // Log successful request
        plugin.getLogger().info("AI response sent (" + requestType + ") to " + player.getName() + " via " + aiClient.getProviderName());
    }

    /**
     * Get provider tag for messages
     */
    private String getProviderTag() {
        String providerName = aiClient.getProviderName();
        switch (providerName.toLowerCase()) {
            case "coze":
                return "南姬";
            case "openai":
                return "南姬";
            case "claude":
                return "南姬";
            default:
                return "南姬";
        }
    }

    /**
     * Send error message to player
     */
    private void sendErrorMessage(Player player, boolean privateMessage) {
        String errorMessage = ChatColor.translateAlternateColorCodes('&',
                plugin.getConfig().getString("chat.messages.api_error", "&c[Sumireko] AI服务暂时不可用，请稍后再试"));

        if (privateMessage) {
            player.sendMessage(errorMessage);
        } else {
            plugin.getServer().broadcastMessage(errorMessage);
        }
    }

    /**
     * Test AI connection
     */
    public CompletableFuture<Boolean> testConnection() {
        return aiClient.testConnection();
    }

    /**
     * Reload AI configuration
     */
    public void reloadConfig() {
        plugin.getLogger().info("Reloading AI configuration...");

        // Shutdown current client
        if (aiClient != null) {
            aiClient.shutdown();
        }

        // Reinitialize with new config
        initializeAIClient();

        plugin.getLogger().info("AI configuration reloaded");
    }

    /**
     * Shutdown AI manager
     */
    public void shutdown() {
        if (aiClient != null) {
            aiClient.shutdown();
            plugin.getLogger().info("AI Manager shutdown completed");
        }
    }

    /**
     * Get current AI client
     */
    public AIClient getAIClient() {
        return aiClient;
    }

    /**
     * Check if AI is properly configured
     */
    public boolean isConfigured() {
        if (aiClient instanceof OpenAIClient) {
            return ((OpenAIClient) aiClient).isConfigValid();
        } else if (aiClient instanceof CozeClient) {
            return ((CozeClient) aiClient).isConfigValid();
        }
        return aiClient != null;
    }
}