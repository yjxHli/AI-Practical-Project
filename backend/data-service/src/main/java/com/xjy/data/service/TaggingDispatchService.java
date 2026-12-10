package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.TaggingResultMapper;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 打标任务投递：校验入库完成后向 ai-tagging-task 投递异步打标任务（INV-09 入库不等待打标）。
 * 消息携带待打标岗位记录快照（ai-service 不直连 data_db），批次业务键=任务编码+任务主键（防任务编码复用撞键）。
 * 序列化/发送/空批次失败显式抛出，由调用方重试。
 * Implements: spec.md#REQ-56、AC-57、INV-09；plan.md#4.4 ai-tagging-task。
 */
@Service
public class TaggingDispatchService {

    private final TaggingResultMapper taggingResultMapper;
    private final MessagePublisher messagePublisher;
    private final ObjectMapper objectMapper;

    public TaggingDispatchService(TaggingResultMapper taggingResultMapper,
                                  MessagePublisher messagePublisher, ObjectMapper objectMapper) {
        this.taggingResultMapper = taggingResultMapper;
        this.messagePublisher = messagePublisher;
        this.objectMapper = objectMapper;
    }

    public void dispatch(long taskId, String taskCode, int totalRecords, int validRecords) {
        if (taskCode == null || taskCode.isBlank()) {
            throw new IllegalArgumentException("打标任务缺少批次业务键（导入任务编码）");
        }
        List<TaggingRecord> records = taggingResultMapper.listTaggingRecords(taskId).stream()
                .map(row -> new TaggingRecord(row.id(), row.companyId(), row.companyName(),
                        row.jobName(), row.jobDescription()))
                .toList();
        if (records.isEmpty()) {
            throw new IllegalStateException("打标任务缺少待打标记录：" + taskCode);
        }
        TaggingTaskMessage message = new TaggingTaskMessage(taskCode, taskId, records);
        try {
            messagePublisher.publish(MqTopic.AI_TAGGING_TASK, message.businessKey(),
                    objectMapper.writeValueAsString(message));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("打标任务消息序列化失败：" + taskCode, ex);
        }
    }

    /** 批次业务键：任务编码+主键，避免任务编码复用（删除后重建）时旧幂等键命中新任务。 */
    public static String businessKey(String taskCode, Long taskId) {
        if (taskCode == null || taskCode.isBlank()) {
            return null;
        }
        return taskId == null ? taskCode : taskCode + "#" + taskId;
    }

    /**
     * 手工补录记录投递打标：无导入批次，按记录主键投递（业务键 MANUAL-{recordId}），与导入数据同一 ai-tagging-task 链路。
     * Implements: spec.md#REQ-75、REQ-56、AC-93；db-design.md#TABLE-16（H-17）。
     */
    public void dispatchManual(long recordId, String sourceChannel) {
        if (recordId <= 0) {
            throw new IllegalArgumentException("手工补录打标缺少记录主键");
        }
        List<TaggingRecord> records =
                taggingResultMapper.listTaggingRecordsByIds(List.of(recordId)).stream()
                        .map(row -> new TaggingRecord(row.id(), row.companyId(), row.companyName(),
                                row.jobName(), row.jobDescription()))
                        .toList();
        if (records.isEmpty()) {
            throw new IllegalStateException("手工补录打标记录不存在：" + recordId);
        }
        TaggingTaskMessage message = new TaggingTaskMessage("MANUAL-" + recordId, null, records);
        try {
            messagePublisher.publish(MqTopic.AI_TAGGING_TASK, message.businessKey(),
                    objectMapper.writeValueAsString(message));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("手工补录打标消息序列化失败：" + recordId, ex);
        }
    }

    /** 打标任务消息体（与 ai-service TaggingConsumer.TaggingTaskMessage 契约一致）。 */
    record TaggingTaskMessage(String taskCode, Long taskId, List<TaggingRecord> records) {

        String businessKey() {
            String key = TaggingDispatchService.businessKey(taskCode, taskId);
            if (key != null) {
                return key;
            }
            if (records != null && !records.isEmpty() && records.get(0) != null) {
                return "MANUAL-" + records.get(0).recordId();
            }
            throw new IllegalArgumentException("打标任务缺少批次业务键 taskCode/记录主键");
        }
    }

    /** 待打标岗位记录快照。 */
    record TaggingRecord(long recordId, Long companyId, String companyName, String jobName,
                         String jobDescription) {
    }
}
