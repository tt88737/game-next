package com.gamenext.common.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 高危配置审计快照递归脱敏与占位符识别工具。
 */
public final class AuditSnapshotSanitizer {

    public static final String MASK = "***";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Set<String> EXACT_SENSITIVE_KEYS = Set.of(
            "secret", "password", "token", "apikey", "api_key",
            "accesskey", "access_key", "secretkey", "secret_key",
            "privatekey", "private_key", "signkey", "sign_key",
            "webhooksecret", "payoutsecret", "apisecret", "appsecret",
            "callbacksecret", "pepper", "totpsecret", "authorization"
    );

    private AuditSnapshotSanitizer() {
    }

    public static boolean isSensitiveKey(String key) {
        if (!StringUtils.hasText(key)) {
            return false;
        }
        String lower = key.trim().toLowerCase(Locale.ROOT);
        if (EXACT_SENSITIVE_KEYS.contains(lower)) {
            return true;
        }
        boolean isTokenKey = lower.contains("token")
                && !lower.equals("tokens")
                && !lower.endsWith("_tokens")
                && !lower.equals("themetokens");
        return lower.contains("password")
                || lower.contains("secret")
                || isTokenKey
                || lower.contains("privatekey")
                || lower.contains("private_key")
                || lower.contains("apikey")
                || lower.contains("api_key")
                || lower.contains("signkey")
                || lower.contains("sign_key")
                || lower.contains("accesskey")
                || lower.contains("access_key")
                || lower.contains("pepper")
                || lower.contains("credential");
    }

    public static boolean isMaskedPlaceholder(String value) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        String trimmed = value.trim();
        return MASK.equals(trimmed) || trimmed.contains("****");
    }

    public static boolean isMaskedPlaceholder(JsonNode node) {
        return node != null && node.isTextual() && isMaskedPlaceholder(node.asText());
    }

    public static String sanitizeToJson(ObjectMapper objectMapper, Object obj) {
        if (obj == null) {
            return null;
        }
        ObjectMapper mapper = objectMapper != null ? objectMapper : MAPPER;
        try {
            JsonNode tree = mapper.valueToTree(obj);
            sanitizeNode(tree, mapper);
            return mapper.writeValueAsString(tree);
        } catch (Exception ex) {
            return null;
        }
    }

    public static String sanitizeJsonString(ObjectMapper objectMapper, String rawJson) {
        if (!StringUtils.hasText(rawJson)) {
            return rawJson;
        }
        ObjectMapper mapper = objectMapper != null ? objectMapper : MAPPER;
        try {
            JsonNode tree = mapper.readTree(rawJson);
            sanitizeNode(tree, mapper);
            return mapper.writeValueAsString(tree);
        } catch (Exception ex) {
            return rawJson;
        }
    }

    public static void sanitizeNode(JsonNode node) {
        sanitizeNode(node, MAPPER);
    }

    public static void sanitizeNode(JsonNode node, ObjectMapper mapper) {
        if (node == null) {
            return;
        }
        if (node instanceof ObjectNode objectNode) {
            Iterator<String> fieldNames = objectNode.fieldNames();
            List<String> keys = new ArrayList<>();
            fieldNames.forEachRemaining(keys::add);
            for (String key : keys) {
                JsonNode child = objectNode.get(key);
                if (child == null || child.isNull()) {
                    continue;
                }
                if (isSensitiveKey(key)) {
                    if (child.isTextual() && !StringUtils.hasText(child.asText())) {
                        continue;
                    }
                    objectNode.put(key, MASK);
                } else if (child.isTextual() && looksLikeJsonObjectOrArray(child.asText())) {
                    try {
                        JsonNode nested = mapper.readTree(child.asText());
                        sanitizeNode(nested, mapper);
                        objectNode.set(key, TextNode.valueOf(mapper.writeValueAsString(nested)));
                    } catch (Exception ignored) {
                        // 非合法 JSON 文本保持原样
                    }
                } else {
                    sanitizeNode(child, mapper);
                }
            }
        } else if (node instanceof ArrayNode arrayNode) {
            for (JsonNode child : arrayNode) {
                sanitizeNode(child, mapper);
            }
        }
    }

    /**
     * 收集快照 JSON 中所有脱敏占位符字段路径（用于 Diff 页面提示）。
     */
    public static List<String> collectMaskedKeys(ObjectMapper objectMapper, String snapshotJson) {
        List<String> keys = new ArrayList<>();
        if (!StringUtils.hasText(snapshotJson)) {
            return keys;
        }
        ObjectMapper mapper = objectMapper != null ? objectMapper : MAPPER;
        try {
            JsonNode tree = mapper.readTree(snapshotJson);
            collectMaskedKeysRecursive(tree, "", keys, mapper);
        } catch (Exception ignored) {
        }
        return keys;
    }

    private static void collectMaskedKeysRecursive(JsonNode node, String prefix, List<String> out, ObjectMapper mapper) {
        if (node == null) {
            return;
        }
        if (node instanceof ObjectNode objectNode) {
            Iterator<String> it = objectNode.fieldNames();
            while (it.hasNext()) {
                String field = it.next();
                String path = StringUtils.hasText(prefix) ? prefix + "." + field : field;
                JsonNode val = objectNode.get(field);
                if (isMaskedPlaceholder(val)) {
                    if (!out.contains(path)) {
                        out.add(path);
                    }
                } else if (val != null && val.isTextual() && looksLikeJsonObjectOrArray(val.asText())) {
                    try {
                        JsonNode nested = mapper.readTree(val.asText());
                        collectMaskedKeysRecursive(nested, path, out, mapper);
                    } catch (Exception ignored) {
                    }
                } else {
                    collectMaskedKeysRecursive(val, path, out, mapper);
                }
            }
        } else if (node instanceof ArrayNode arr) {
            for (int i = 0; i < arr.size(); i++) {
                collectMaskedKeysRecursive(arr.get(i), prefix + "[" + i + "]", out, mapper);
            }
        }
    }

    /**
     * 合并内嵌 JSON 字符串中的敏感字段：若目标包含占位符，则保留现有真实值并记录 preservedKeys。
     */
    public static String mergeJsonStringPreservingSecrets(ObjectMapper mapper,
                                                         String existingJson,
                                                         String targetJson,
                                                         String pathPrefix,
                                                         List<String> preservedKeys) {
        if (!StringUtils.hasText(targetJson)) {
            return targetJson == null ? "" : targetJson;
        }
        if (isMaskedPlaceholder(targetJson)) {
            if (preservedKeys != null && !preservedKeys.contains(pathPrefix)) {
                preservedKeys.add(pathPrefix);
            }
            return existingJson == null ? "" : existingJson;
        }
        try {
            JsonNode targetNode = mapper.readTree(targetJson);
            JsonNode existingNode = StringUtils.hasText(existingJson) ? mapper.readTree(existingJson) : mapper.createObjectNode();
            if (targetNode instanceof ObjectNode targetObj && existingNode instanceof ObjectNode existingObj) {
                mergeObjectPreservingSecrets(existingObj, targetObj, pathPrefix, preservedKeys, mapper);
                return mapper.writeValueAsString(targetObj);
            }
            return targetJson;
        } catch (Exception ex) {
            return targetJson;
        }
    }

    public static void mergeObjectPreservingSecrets(ObjectNode existingObj,
                                                    ObjectNode targetObj,
                                                    String pathPrefix,
                                                    List<String> preservedKeys,
                                                    ObjectMapper mapper) {
        List<String> keys = new ArrayList<>();
        targetObj.fieldNames().forEachRemaining(keys::add);
        for (String key : keys) {
            String path = StringUtils.hasText(pathPrefix) ? pathPrefix + "." + key : key;
            JsonNode targetVal = targetObj.get(key);
            JsonNode existingVal = existingObj.get(key);
            if (isMaskedPlaceholder(targetVal)) {
                if (existingVal != null) {
                    targetObj.set(key, existingVal.deepCopy());
                } else {
                    targetObj.remove(key);
                }
                if (preservedKeys != null && !preservedKeys.contains(path)) {
                    preservedKeys.add(path);
                }
            } else if (targetVal instanceof ObjectNode tChild && existingVal instanceof ObjectNode eChild) {
                mergeObjectPreservingSecrets(eChild, tChild, path, preservedKeys, mapper);
            } else if (targetVal != null && targetVal.isTextual() && looksLikeJsonObjectOrArray(targetVal.asText())
                    && existingVal != null && existingVal.isTextual()) {
                String merged = mergeJsonStringPreservingSecrets(mapper, existingVal.asText(), targetVal.asText(), path, preservedKeys);
                targetObj.put(key, merged);
            }
        }
    }

    private static boolean looksLikeJsonObjectOrArray(String s) {
        if (!StringUtils.hasText(s)) {
            return false;
        }
        String t = s.trim();
        return (t.startsWith("{") && t.endsWith("}")) || (t.startsWith("[") && t.endsWith("]"));
    }
}
