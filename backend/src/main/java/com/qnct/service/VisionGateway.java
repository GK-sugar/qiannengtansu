package com.qnct.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 多模态视觉网关（API-2：化验单识别 qwen3-vl-plus）
 * 有 Key → 百炼 OpenAI 兼容协议携带图片真实读图；无 Key / 调用失败 → 明确报错，不返回内置样例。
 */
@Slf4j
@Service
public class VisionGateway {

    @Value("${app.llm.api-key:}")
    private String apiKey;

    @Value("${app.llm.base-url:https://dashscope.aliyuncs.com/compatible-mode/v1}")
    private String baseUrl;

    @Value("${app.llm.vl-model:qwen3-vl-plus}")
    private String vlModel;

    private final ObjectMapper objectMapper;

    public VisionGateway(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** 化验单字段：灰分/硫分/低位发热量等 */
    public Map<String, Object> extractLabFields(String base64Image) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new BizException(503, "化验单识别服务未配置：缺少多模态视觉模型 Key，请手工录入或联系管理员配置");
        }
        if (base64Image == null || base64Image.isBlank()) {
            throw new BizException(400, "请上传化验单照片后再识别");
        }
        try {
            String dataUrl = base64Image.startsWith("data:") ? base64Image
                    : "data:image/jpeg;base64," + base64Image;
            String prompt = "你是煤质化验单识别专家。请读取图片中的化验单/检测报告，提取以下字段并只输出 JSON，不要解释："
                    + "{\"coalName\":\"煤种\",\"ash\":灰分Aad百分数数字,\"sulfur\":全硫St,d百分数数字,"
                    + "\"ncv\":低位发热量Qnet,ar数字(单位GJ/t，若单上为MJ/kg数值相同，若为kcal/kg请除以239换算),"
                    + "\"moisture\":全水分Mt百分数数字,\"volatile\":挥发分Vdaf百分数数字,"
                    + "\"reportNo\":\"报告编号\",\"confidence\":0到1的识别置信度}。"
                    + "图中没有的字段填 null，数值保留两位小数。";
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", vlModel);
            body.put("messages", List.of(Map.of("role", "user", "content", List.of(
                    Map.of("type", "image_url", "image_url", Map.of("url", dataUrl)),
                    Map.of("type", "text", "text", prompt)))));
            body.put("temperature", 0.1);

            JsonNode resp = RestClient.create(baseUrl)
                    .post().uri("/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .body(body)
                    .retrieve().body(JsonNode.class);
            String text = resp == null ? "" : resp.path("choices").path(0).path("message").path("content").asText("");
            JsonNode fields = objectMapper.readTree(extractJson(text));
            if (fields.isMissingNode() || fields.isEmpty()) {
                throw new BizException(503, "化验单识别未返回有效字段，请检查图片清晰度或手工录入");
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("reportNo", fields.path("reportNo").asText(null));
            m.put("coalName", fields.path("coalName").asText(null));
            m.put("ash", num(fields.path("ash")));
            m.put("sulfur", num(fields.path("sulfur")));
            m.put("ncv", num(fields.path("ncv")));
            m.put("moisture", num(fields.path("moisture")));
            m.put("volatile", num(fields.path("volatile")));
            m.put("confidence", fields.path("confidence").asDouble(0.95));
            return m;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("qwen3-vl-plus 读图失败：{}", e.getMessage());
            throw new BizException(503, "化验单识别服务调用失败，请稍后重试或手工录入");
        }
    }

    private Object num(JsonNode n) {
        return n.isNumber() ? Math.round(n.asDouble() * 100) / 100.0 : null;
    }

    private String extractJson(String raw) {
        int a = raw.indexOf('{');
        int b = raw.lastIndexOf('}');
        return (a >= 0 && b > a) ? raw.substring(a, b + 1) : "{}";
    }
}