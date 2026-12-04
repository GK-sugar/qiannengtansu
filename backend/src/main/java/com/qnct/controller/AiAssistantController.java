package com.qnct.controller;

import com.qnct.common.BizException;
import com.qnct.config.RateLimit;
import com.qnct.common.Result;
import com.qnct.dto.AssistantChatRequest;
import com.qnct.security.LoginUser;
import com.qnct.security.SecurityUtils;
import com.qnct.service.AiAssistantService;
import com.qnct.service.AiConversationService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 全站 AI 助手「小碳」：SSE 流式问答，事件 {delta} / {nav:[...]} / {done, live}。
 * 所有已登录角色可用，回答范围由角色页面目录与数据权限约束。
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiAssistantController {

    private final AiAssistantService service;
    private final AiConversationService conversations;

    public AiAssistantController(AiAssistantService service, AiConversationService conversations) {
        this.service = service;
        this.conversations = conversations;
    }

    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @RateLimit(requests = 10, seconds = 60, key = "assistant:chat")
    public SseEmitter chat(@Valid @RequestBody AssistantChatRequest req) {
        String msg = req.message() == null ? "" : req.message();
        if (msg.length() > 2000) throw new BizException(400, "消息过长，最多 2000 字");
        if (req.history() != null && req.history().stream()
                .anyMatch(h -> h.content() != null && h.content().length() > 2000)) {
            throw new BizException(400, "历史消息单条最多 2000 字");
        }
        LoginUser user = SecurityUtils.current();
        List<Map<String, String>> history = req.history() == null ? null : req.history().stream()
                .filter(h -> h.content() != null
                        && ("user".equals(h.role()) || "assistant".equals(h.role())))
                .map(h -> Map.of("role", h.role(), "content", h.content()))
                .toList();
        if (history != null && history.size() > 20) {
            history = history.subList(history.size() - 20, history.size());
        }
        AiAssistantService.Reply reply = service.answer(user, req.message(), history, req.page(), req.locale());
        String requestedSessionId = req.sessionId() == null || req.sessionId().isBlank()
                ? UUID.randomUUID().toString()
                : (req.sessionId().length() > 64 ? req.sessionId().substring(0, 64) : req.sessionId());
        final String sessionId = conversations.saveExchange(user.getId(), user.getOrgId(), requestedSessionId,
                req.message(), reply.text(), reply.live());
        List<Map<String, String>> nav = reply.nav().stream()
                .map(n -> Map.of("path", n.path(), "title", n.title(),
                        "titleEn", n.titleEn() == null ? n.title() : n.titleEn()))
                .toList();

        SseEmitter emitter = new SseEmitter(120_000L);
        new Thread(() -> {
            try {
                String answer = reply.text();
                int step = 20;
                for (int i = 0; i < answer.length(); i += step) {
                    emitter.send(SseEmitter.event().name("message")
                            .data(Map.of("delta", answer.substring(i, Math.min(answer.length(), i + step)))));
                    Thread.sleep(30);
                }
                if (!nav.isEmpty()) {
                    emitter.send(SseEmitter.event().name("message").data(Map.of("nav", nav)));
                }
                emitter.send(SseEmitter.event().name("message")
                        .data(Map.of("done", true, "live", reply.live(), "sessionId", sessionId)));
                emitter.complete();
            } catch (IOException | InterruptedException e) {
                emitter.completeWithError(e);
            }
        }, "ai-assistant-sse").start();
        return emitter;
    }

    /** 当前用户指定会话的历史消息（用于刷新后恢复对话） */
    @GetMapping("/history")
    public Result<List<Map<String, Object>>> history(@RequestParam String sessionId) {
        LoginUser user = SecurityUtils.current();
        return Result.ok(conversations.history(user.getId(), sessionId));
    }
}
