package com.qnct.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** AI 会话持久化：复用 ai_conversation / ai_message 表，按用户 + 前端 sessionId 归档 */
@Slf4j
@Service
public class AiConversationService {

    private final JdbcTemplate jdbc;

    public AiConversationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String saveExchange(Long userId, Long orgId, String sessionId,
                               String question, String answer, boolean live) {
        if (userId == null || sessionId == null || sessionId.isBlank()) return sessionId;
        String sid = sessionId.length() > 64 ? sessionId.substring(0, 64) : sessionId;
        try {
            List<Long> ids = jdbc.queryForList(
                    "SELECT id FROM ai_conversation WHERE user_id=? AND session_id=? ORDER BY id DESC LIMIT 1",
                    Long.class, userId, sid);
            String model = live ? "qwen-plus" : "knowledge-base";
            Long conversationId;
            if (ids.isEmpty()) {
                String title = question == null ? "AI 对话" : question.strip();
                if (title.isBlank()) title = "AI 对话";
                if (title.length() > 128) title = title.substring(0, 128);
                String insert = "INSERT INTO ai_conversation (user_id,org_id,session_id,title,model,status,create_time,update_time) "
                        + "VALUES (?,?,?,?,?,'ACTIVE',NOW(),NOW())";
                String finalTitle = title;
                KeyHolder keyHolder = new GeneratedKeyHolder();
                jdbc.update(con -> {
                    PreparedStatement ps = con.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS);
                    ps.setObject(1, userId);
                    ps.setObject(2, orgId);
                    ps.setString(3, sid);
                    ps.setString(4, finalTitle);
                    ps.setString(5, model);
                    return ps;
                }, keyHolder);
                Number key = keyHolder.getKey();
                conversationId = key == null ? null : key.longValue();
            } else {
                conversationId = ids.get(0);
                jdbc.update("UPDATE ai_conversation SET update_time=NOW(), model=? WHERE id=?", model, conversationId);
            }
            if (conversationId != null) {
                jdbc.update("INSERT INTO ai_message (conversation_id,role,content,model,create_time) "
                        + "VALUES (?,?,?,?,NOW())", conversationId, "USER", cut(question, 4000), model);
                jdbc.update("INSERT INTO ai_message (conversation_id,role,content,model,create_time) "
                        + "VALUES (?,?,?,?,NOW())", conversationId, "ASSISTANT", cut(answer, 20000), model);
            }
        } catch (Exception e) {
            log.debug("AI 会话归档失败：{}", e.getMessage());
        }
        return sid;
    }

    public List<Map<String, Object>> history(Long userId, String sessionId) {
        if (userId == null || sessionId == null || sessionId.isBlank()) return List.of();
        try {
            List<Map<String, Object>> rows = new ArrayList<>(jdbc.queryForList(
                    "SELECT m.role, m.content, DATE_FORMAT(m.create_time, '%Y-%m-%d %H:%i:%s') AS create_time "
                            + "FROM ai_message m JOIN ai_conversation c ON c.id = m.conversation_id "
                            + "WHERE c.user_id = ? AND c.session_id = ? AND m.role IN ('USER','ASSISTANT') "
                            + "ORDER BY m.id DESC LIMIT 50", userId, sessionId));
            Collections.reverse(rows);
            return rows;
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String cut(String value, int max) {
        String s = value == null ? "" : value;
        return s.length() > max ? s.substring(0, max) : s;
    }
}
