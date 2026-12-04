package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 质量处理台账持久化：问题类型/数据量/动作/规则编码快照/处理人/时间。
 * Implements: spec.md#REQ-76、AC-94；db-design.md#TABLE-44、LR-08。
 */
@Mapper
public interface QualityLedgerMapper {

    @Insert("INSERT INTO quality_process_log (import_task_code, issue_type, record_count, action,"
            + " rule_code, handled_by, handled_at)"
            + " VALUES (#{importTaskCode}, #{issueType}, #{recordCount}, #{action},"
            + " #{ruleCode}, #{handledBy}, #{handledAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(LedgerEntry entry);

    @Select("<script>"
            + "SELECT COUNT(*) FROM quality_process_log"
            + "<where><if test='batchId != null'>AND import_task_code = #{batchId}</if></where>"
            + "</script>")
    long countByBatch(@Param("batchId") String batchId);

    @Select("<script>"
            + "SELECT id, import_task_code, issue_type, record_count, action, rule_code, handled_by,"
            + " handled_at FROM quality_process_log"
            + "<where><if test='batchId != null'>AND import_task_code = #{batchId}</if></where>"
            + " ORDER BY handled_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "import_task_code", javaType = String.class),
            @Arg(column = "issue_type", javaType = String.class),
            @Arg(column = "record_count", javaType = Integer.class),
            @Arg(column = "action", javaType = String.class),
            @Arg(column = "rule_code", javaType = String.class),
            @Arg(column = "handled_by", javaType = String.class),
            @Arg(column = "handled_at", javaType = LocalDateTime.class)
    })
    List<LedgerRow> pageByBatch(@Param("batchId") String batchId, @Param("limit") long limit,
                                @Param("offset") long offset);

    record LedgerRow(Long id, String importTaskCode, String issueType, Integer recordCount,
                     String action, String ruleCode, String handledBy, LocalDateTime handledAt) {
    }

    /** 台账写入行（id 由数据库回填；issue_type 取值见 db-design IssueType）。 */
    class LedgerEntry {

        private Long id;
        private final String importTaskCode;
        private final String issueType;
        private final Integer recordCount;
        private final String action;
        private final String ruleCode;
        private final String handledBy;
        private final LocalDateTime handledAt;

        public LedgerEntry(String importTaskCode, String issueType, Integer recordCount,
                           String action, String ruleCode, String handledBy,
                           LocalDateTime handledAt) {
            this.importTaskCode = importTaskCode;
            this.issueType = issueType;
            this.recordCount = recordCount;
            this.action = action;
            this.ruleCode = ruleCode;
            this.handledBy = handledBy;
            this.handledAt = handledAt;
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getImportTaskCode() {
            return importTaskCode;
        }

        public String getIssueType() {
            return issueType;
        }

        public Integer getRecordCount() {
            return recordCount;
        }

        public String getAction() {
            return action;
        }

        public String getRuleCode() {
            return ruleCode;
        }

        public String getHandledBy() {
            return handledBy;
        }

        public LocalDateTime getHandledAt() {
            return handledAt;
        }
    }
}
