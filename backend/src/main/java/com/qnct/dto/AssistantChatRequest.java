package com.qnct.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

/** 全站 AI 助手请求：附带当前页面路径与界面语言，便于结合上下文回答 */
public record AssistantChatRequest(
        @NotBlank String message,
        List<ChatRequest.ChatMessage> history,
        String page,
        String locale,
        String sessionId) {
}
