package com.xjy.ai.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.ai.mapper.ModelConfigMapper;
import com.xjy.ai.model.ModelConfig;
import com.xjy.ai.model.RoutePolicyCommand;
import com.xjy.ai.model.RoutePolicyVO;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 模型主备路由：主模型连续失败/超时/错误率达阈值自动回落备用模型，恢复后自动切回；
 * 切换经 audit-log 汇聚 user-service 操作日志（AC-70 留痕，发送失败记 ERROR 不阻断推理）。
 * 策略字段落 model_config（route_role/route_trigger_json/route_enabled），主备唯一性由应用层校验。
 * Implements: spec.md#REQ-68、AC-70、UH-11；plan.md#3.2 /api/v1/admin/models/route-policy；
 * db-design.md#TABLE-08 model_config。
 */
@Service
public class ModelRouteService {

    private static final Logger log = LoggerFactory.getLogger(ModelRouteService.class);
    private static final String ROLE_PRIMARY = "PRIMARY";
    private static final String ROLE_BACKUP = "BACKUP";
    private static final String AUDIT_PATH = "/api/v1/admin/models/route-policy";
    private static final String AUDIT_METHOD = "MODEL_ROUTE";
    private static final int WINDOW_SIZE = 20;
    private static final int MIN_ERROR_RATE_SAMPLES = 5;
    private static final int DEFAULT_CONSECUTIVE_FAILURES = 3;
    /** 与技能抽取正常耗时对齐：单次调用超过 30s 才计为路由失败，避免 10~20s 的正常响应触发主备切换。 */
    private static final long DEFAULT_TIMEOUT_MILLIS = 30_000L;
    private static final int DEFAULT_ERROR_RATE_PCT = 50;

    private final ModelConfigMapper modelConfigMapper;
    private final MessagePublisher messagePublisher;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final ModelRuntimeRegistry modelRuntimeRegistry;
    private final Map<Long, AttemptWindow> windows = new ConcurrentHashMap<>();

    private volatile RoutePolicy cachedPolicy;
    private Long activeModelId;

    public ModelRouteService(ModelConfigMapper modelConfigMapper, MessagePublisher messagePublisher,
                             ObjectMapper objectMapper, Clock clock,
                             ModelRuntimeRegistry modelRuntimeRegistry) {
        this.modelConfigMapper = modelConfigMapper;
        this.messagePublisher = messagePublisher;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.modelRuntimeRegistry = modelRuntimeRegistry;
    }

    /**
     * 当前生效模型：路由策略启用时按主备与回落状态选择；
     * 策略未启用时优先选择“已启用且已载入运行时”的最新模型（新配置的真实模型启用后立即可用），
     * 没有已载入模型时回退到策略主模型。
     */
    public Long selectModel() {
        RoutePolicy policy = policy();
        if (policy.primaryModelId() == null) {
            return newestEnabledApplied(null);
        }
        if (!policy.enabled()) {
            Long newest = newestEnabledApplied(policy.primaryModelId());
            return newest != null ? newest : policy.primaryModelId();
        }
        synchronized (this) {
            Long active = currentActive(policy);
            // 路由主模型被停用/未载入运行时但仍有其他已启用且已载入模型时，改用可用模型，避免误报 503。
            if (modelRuntimeRegistry.find(active) == null) {
                Long newest = newestEnabledApplied(null);
                if (newest != null) {
                    activeModelId = newest;
                    return newest;
                }
            }
            return active;
        }
    }

    private Long newestEnabledApplied(Long excludeModelId) {
        return modelConfigMapper.selectList(null).stream()
                .filter(model -> "ENABLED".equals(model.getStatus()))
                .filter(model -> excludeModelId == null
                        || !excludeModelId.equals(model.getModelId()))
                .map(ModelConfig::getModelId)
                .filter(modelId -> modelRuntimeRegistry.find(modelId) != null)
                .max(Long::compareTo)
                .orElse(null);
    }

    /**
     * 记录一次模型调用结果并评估切换：超时计为失败；主模型恢复后切回。
     * Implements: spec.md#AC-70、UH-11。
     */
    public void recordResult(long modelId, boolean success, long latencyMillis) {
        RoutePolicy policy = policy();
        if (!policy.enabled() || policy.primaryModelId() == null) {
            return;
        }
        boolean effectiveSuccess = success && latencyMillis <= policy.timeoutMillis();
        AttemptWindow window = windows.computeIfAbsent(modelId, key -> new AttemptWindow());
        synchronized (this) {
            window.record(effectiveSuccess);
            Long active = currentActive(policy);
            if (Objects.equals(active, policy.primaryModelId())) {
                if (Objects.equals(modelId, policy.primaryModelId())
                        && policy.backupModelId() != null && window.triggered(policy)) {
                    activeModelId = policy.backupModelId();
                    auditSwitch("模型路由自动回落：主模型 " + policy.primaryModelId()
                            + " 连续失败达阈值，切换至备用模型 " + policy.backupModelId());
                }
            } else if (Objects.equals(active, policy.backupModelId())
                    && Objects.equals(modelId, policy.primaryModelId()) && effectiveSuccess) {
                activeModelId = policy.primaryModelId();
                auditSwitch("模型路由自动切回：主模型 " + policy.primaryModelId()
                        + " 已恢复，切回主模型");
            }
        }
    }

    public RoutePolicyVO currentPolicy() {
        synchronized (this) {
            cachedPolicy = loadPolicy();
            return toVO(cachedPolicy);
        }
    }

    /** 保存路由策略：校验主备唯一与阈值边界，重写 route_role/route_trigger_json/route_enabled。 */
    public RoutePolicyVO putPolicy(RoutePolicyCommand command) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "路由策略参数不能为空");
        }
        if (command.primaryModelId() == null || command.backupModelId() == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "主模型与备用模型均不能为空");
        }
        if (command.primaryModelId().equals(command.backupModelId())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "主模型与备用模型不能相同");
        }
        int consecutiveFailures = command.consecutiveFailures() == null
                ? DEFAULT_CONSECUTIVE_FAILURES : command.consecutiveFailures();
        if (consecutiveFailures < 1) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "连续失败次数必须大于 0");
        }
        long timeoutMillis = command.timeoutMillis() == null
                ? DEFAULT_TIMEOUT_MILLIS : command.timeoutMillis();
        if (timeoutMillis <= 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "超时阈值必须大于 0");
        }
        int errorRatePct = command.errorRatePct() == null
                ? DEFAULT_ERROR_RATE_PCT : command.errorRatePct();
        if (errorRatePct < 0 || errorRatePct > 100) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "错误率阈值必须在 0~100 之间");
        }
        boolean enabled = Boolean.TRUE.equals(command.enabled());

        List<ModelConfig> models = modelConfigMapper.selectList(null);
        Map<Long, ModelConfig> byId = models.stream()
                .collect(java.util.stream.Collectors.toMap(ModelConfig::getModelId, model -> model));
        if (!byId.containsKey(command.primaryModelId())) {
            throw new ApiException(ErrorCode.NOT_FOUND, "模型不存在：" + command.primaryModelId());
        }
        if (!byId.containsKey(command.backupModelId())) {
            throw new ApiException(ErrorCode.NOT_FOUND, "模型不存在：" + command.backupModelId());
        }

        String triggerJson = writeTrigger(consecutiveFailures, timeoutMillis, errorRatePct);
        for (ModelConfig model : models) {
            String role = null;
            if (Objects.equals(model.getModelId(), command.primaryModelId())) {
                role = ROLE_PRIMARY;
            } else if (Objects.equals(model.getModelId(), command.backupModelId())) {
                role = ROLE_BACKUP;
            }
            Integer routeEnabled = role != null && enabled ? 1 : 0;
            String trigger = role == null ? null : triggerJson;
            if (!Objects.equals(model.getRouteRole(), role)
                    || !Objects.equals(model.getRouteEnabled(), routeEnabled)
                    || !Objects.equals(model.getRouteTriggerJson(), trigger)) {
                model.setRouteRole(role);
                model.setRouteEnabled(routeEnabled);
                model.setRouteTriggerJson(trigger);
                modelConfigMapper.updateById(model);
            }
        }

        RoutePolicy policy = new RoutePolicy(command.primaryModelId(), command.backupModelId(),
                consecutiveFailures, timeoutMillis, errorRatePct, enabled);
        synchronized (this) {
            cachedPolicy = policy;
            activeModelId = command.primaryModelId();
            windows.clear();
            return toVO(policy);
        }
    }

    private RoutePolicy policy() {
        RoutePolicy policy = cachedPolicy;
        if (policy == null) {
            synchronized (this) {
                if (cachedPolicy == null) {
                    cachedPolicy = loadPolicy();
                }
                policy = cachedPolicy;
            }
        }
        return policy;
    }

    /** 模型配置变更（如删除）后失效路由缓存，下一次选择按库中最新主备重新加载。 */
    public void clearPolicyCache() {
        synchronized (this) {
            cachedPolicy = null;
            activeModelId = null;
            windows.clear();
        }
    }

    private RoutePolicy loadPolicy() {
        List<ModelConfig> models = modelConfigMapper.selectList(null);
        ModelConfig primary = null;
        ModelConfig backup = null;
        for (ModelConfig model : models) {
            if (ROLE_PRIMARY.equals(model.getRouteRole())) {
                primary = model;
            } else if (ROLE_BACKUP.equals(model.getRouteRole())) {
                backup = model;
            }
        }
        if (primary == null) {
            return new RoutePolicy(null, backup == null ? null : backup.getModelId(),
                    DEFAULT_CONSECUTIVE_FAILURES, DEFAULT_TIMEOUT_MILLIS, DEFAULT_ERROR_RATE_PCT,
                    false);
        }
        Trigger trigger = parseTrigger(primary.getRouteTriggerJson());
        boolean enabled = primary.getRouteEnabled() != null && primary.getRouteEnabled() == 1;
        return new RoutePolicy(primary.getModelId(),
                backup == null ? null : backup.getModelId(), trigger.consecutiveFailures(),
                trigger.timeoutMillis(), trigger.errorRatePct(), enabled);
    }

    private Long currentActive(RoutePolicy policy) {
        if (activeModelId == null) {
            activeModelId = policy.primaryModelId();
        }
        return activeModelId;
    }

    private Trigger parseTrigger(String json) {
        if (json == null || json.isBlank()) {
            return new Trigger(DEFAULT_CONSECUTIVE_FAILURES, DEFAULT_TIMEOUT_MILLIS,
                    DEFAULT_ERROR_RATE_PCT);
        }
        try {
            Trigger trigger = objectMapper.readValue(json, Trigger.class);
            if (trigger == null) {
                return new Trigger(DEFAULT_CONSECUTIVE_FAILURES, DEFAULT_TIMEOUT_MILLIS,
                        DEFAULT_ERROR_RATE_PCT);
            }
            return new Trigger(
                    trigger.consecutiveFailures() == null
                            ? DEFAULT_CONSECUTIVE_FAILURES : trigger.consecutiveFailures(),
                    trigger.timeoutMillis() == null
                            ? DEFAULT_TIMEOUT_MILLIS : trigger.timeoutMillis(),
                    trigger.errorRatePct() == null
                            ? DEFAULT_ERROR_RATE_PCT : trigger.errorRatePct());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("模型路由触发条件配置非法：" + json, ex);
        }
    }

    private String writeTrigger(int consecutiveFailures, long timeoutMillis, int errorRatePct) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "consecutiveFailures", consecutiveFailures,
                    "timeoutMillis", timeoutMillis,
                    "errorRatePct", errorRatePct));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("模型路由触发条件序列化失败", ex);
        }
    }

    /**
     * 切换留痕：经 audit-log Topic 汇聚 user-service 操作日志；发送失败仅 ERROR 记录，不阻断推理。
     */
    private void auditSwitch(String operation) {
        String businessKey = "MODEL-ROUTE-" + UUID.randomUUID();
        RouteAuditMessage message = new RouteAuditMessage(0L, operation, AUDIT_METHOD, AUDIT_PATH,
                businessKey, Instant.now(clock).toString());
        try {
            messagePublisher.publish(MqTopic.AUDIT_LOG, businessKey,
                    objectMapper.writeValueAsString(message));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("模型路由切换审计消息序列化失败", ex);
        } catch (RuntimeException ex) {
            log.error("模型路由切换审计发送失败 operation={}", operation, ex);
        }
    }

    private RoutePolicyVO toVO(RoutePolicy policy) {
        Long active = null;
        synchronized (this) {
            if (policy.enabled() && policy.primaryModelId() != null) {
                active = currentActive(policy);
            }
        }
        return new RoutePolicyVO(policy.primaryModelId(), policy.backupModelId(),
                policy.consecutiveFailures(), policy.timeoutMillis(), policy.errorRatePct(),
                policy.enabled(), active);
    }

    private record RoutePolicy(Long primaryModelId, Long backupModelId, int consecutiveFailures,
                               long timeoutMillis, int errorRatePct, boolean enabled) {
    }

    private record Trigger(Integer consecutiveFailures, Long timeoutMillis, Integer errorRatePct) {
    }

    private record RouteAuditMessage(long userId, String operation, String method, String path,
                                     String traceId, String occurredAt) {
    }

    /** 滑动窗口：最近 {@link #WINDOW_SIZE} 次调用的成败，连续失败与错误率共用。 */
    private static final class AttemptWindow {

        private final Deque<Boolean> results = new ArrayDeque<>();
        private int consecutiveFailures;

        void record(boolean success) {
            results.addLast(success);
            if (results.size() > WINDOW_SIZE) {
                results.removeFirst();
            }
            consecutiveFailures = success ? 0 : consecutiveFailures + 1;
        }

        boolean triggered(RoutePolicy policy) {
            if (consecutiveFailures >= policy.consecutiveFailures()) {
                return true;
            }
            if (results.size() < MIN_ERROR_RATE_SAMPLES) {
                return false;
            }
            long failures = results.stream().filter(result -> !result).count();
            return failures * 100 >= (long) policy.errorRatePct() * results.size();
        }
    }
}
