package club.nankai.mc.sumireko.ai.models;

import java.util.List;

/**
 * OpenAI Chat Completions API response model
 */
public class ChatResponse {
    private List<Choice> choices;

    // Error handling
    private Error error;

    public void setId(String id) {
    }

    public void setCreated(Long created) {
    }

    public void setModel(String model) {
    }

    public void setChoices(List<Choice> choices) {
        this.choices = choices;
    }

    public void setUsage(Usage usage) {
    }

    public void setError(Error error) {
        this.error = error;
    }

    /**
     * Get the first choice message content
     */
    public String getContent() {
        if (choices != null && !choices.isEmpty() && choices.get(0).getMessage() != null) {
            return choices.get(0).getMessage().getContent();
        }
        return null;
    }

    /**
     * Check if the response has an error
     */
    public boolean hasError() {
        return error != null;
    }

    /**
     * Get error message
     */
    public String getErrorMessage() {
        return error != null ? error.getMessage() : null;
    }

    public static class Choice {
        private ChatMessage message;

        public void setIndex(Integer index) {
        }

        public ChatMessage getMessage() {
            return message;
        }

        public void setMessage(ChatMessage message) {
            this.message = message;
        }

        public void setFinishReason(String finishReason) {
        }
    }

    public static class Usage {

        public void setPromptTokens(Integer promptTokens) {
        }

        public void setCompletionTokens(Integer completionTokens) {
        }

        public void setTotalTokens(Integer totalTokens) {
        }
    }

    public static class Error {
        private String message;

        // Getters and setters
        public String getMessage() {
            return message;
        }

        public void setMessage(String message) {
            this.message = message;
        }

        public void setType(String type) {
        }

    }
}