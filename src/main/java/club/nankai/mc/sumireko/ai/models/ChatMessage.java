package club.nankai.mc.sumireko.ai.models;


/**
 * Represents a chat message in OpenAI format
 */
public class ChatMessage {
    private final String role;
    private final String content;
    private String name;

    public ChatMessage(String role, String content) {
        this.role = role;
        this.content = content;
    }

    public ChatMessage(String role, String content, String name) {
        this.role = role;
        this.content = content;
        this.name = name;
    }

    // Helper methods for common roles
    public static ChatMessage system(String content) {
        return new ChatMessage("system", content);
    }

    public static ChatMessage user(String content) {
        return new ChatMessage("user", content);
    }

    public static ChatMessage user(String content, String name) {
        return new ChatMessage("user", content, name);
    }

    // Getters and setters
    public String getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }

    @Override
    public String toString() {
        return String.format("ChatMessage{role='%s', content='%s', name='%s'}", role, content, name);
    }
}