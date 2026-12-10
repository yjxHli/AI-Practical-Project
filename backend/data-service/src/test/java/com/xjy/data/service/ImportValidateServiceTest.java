package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.mapper.ImportValidateMapper;
import com.xjy.data.mapper.JobRecordMapper;
import com.xjy.data.mapper.TaggingResultMapper;
import com.xjy.data.model.CompanyRef;
import com.xjy.data.model.JobRecordEntity;
import com.xjy.data.model.JobTagEntity;
import com.xjy.data.quality.QualityRuleExecutor;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T082：校验入库 Service 测试（6 项必填/3 字段重复/行业回填/手动触发/临时表分流/无部分入库/统计）。
 * Implements: spec.md#REQ-05、AC-05、AC-56、INV-01、INV-08；plan.md#3.2 导入链路（spec v2.50.0）。
 */
class ImportValidateServiceTest {

    private static final long TASK_ID = 1L;

    private final ImportTaskMapper importTaskMapper = mock(ImportTaskMapper.class);
    private final ImportValidateMapper importValidateMapper = mock(ImportValidateMapper.class);
    private final JobRecordMapper jobRecordMapper = mock(JobRecordMapper.class);
    private final TaggingResultMapper taggingResultMapper = mock(TaggingResultMapper.class);
    private final ImportAuditService importAuditService = mock(ImportAuditService.class);
    private final TaggingDispatchService taggingDispatchService = mock(TaggingDispatchService.class);
    private final QualityRuleExecutor qualityRuleExecutor = mock(QualityRuleExecutor.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AtomicLong idSequence = new AtomicLong(100);
    private ImportValidateService service;
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
        now = LocalDateTime.now(clock);
        when(importTaskMapper.findTaskById(TASK_ID)).thenReturn(new ImportTaskMapper.TaskSummary(
                TASK_ID, "IMP-1", "jobs.csv", "/tmp/jobs.csv", 24L, 2, "PROCESSED"));
        when(jobRecordMapper.findActiveKeysByCompany(anyString())).thenReturn(List.of());
        when(importValidateMapper.findCompany(anyString())).thenReturn(null);
        when(importValidateMapper.insertCompany(any())).thenAnswer(invocation -> {
            CompanyRef company = invocation.getArgument(0);
            company.setId(9L);
            return 1;
        });
        when(importValidateMapper.insertJobRecord(any())).thenAnswer(invocation -> {
            JobRecordEntity record = invocation.getArgument(0);
            record.setId(idSequence.getAndIncrement());
            return 1;
        });
        when(taggingResultMapper.insertJobTag(any())).thenAnswer(invocation -> {
            JobTagEntity tag = invocation.getArgument(0);
            tag.setId(idSequence.getAndIncrement());
            return 1;
        });
        when(taggingResultMapper.findStdTagId(anyString(), anyString())).thenReturn(null);
        service = new ImportValidateService(importTaskMapper, importValidateMapper,
                taggingResultMapper, new DuplicateCheckService(jobRecordMapper),
                new ImportTaskStateMachine(), importAuditService, taggingDispatchService,
                qualityRuleExecutor, mock(com.xjy.data.stats.DashboardCache.class),
                new StandardTagMatcher(), objectMapper, clock);
    }

    @Test
    @DisplayName("T312 B 表职位标签导入：原文保留、类型=技能、来源=IMPORTED，并建立标准标签映射")
    void t312_importRawTags() throws Exception {
        Map<String, String> payload =
                validPayload("B公司", "Java开发工程师", "南京", "2026-11-01", "互联网");
        payload.put("jobTags", "Java、Spring Boot; Python Java");
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(row(2, payload)));

        service.validateAndIngest(TASK_ID);

        ArgumentCaptor<JobTagEntity> tagCaptor = ArgumentCaptor.forClass(JobTagEntity.class);
        verify(taggingResultMapper, times(4)).insertJobTag(tagCaptor.capture());
        assertThat(tagCaptor.getAllValues()).extracting(JobTagEntity::getTagName)
                .containsExactly("Java", "Spring", "Boot", "Python");
        assertThat(tagCaptor.getAllValues()).allSatisfy(tag -> {
            assertThat(tag.getTagType()).isEqualTo("技能");
            assertThat(tag.getTagSource()).isEqualTo("IMPORTED");
        });
        verify(taggingResultMapper, times(4))
                .insertImportedTagMapping(anyLong(), org.mockito.ArgumentMatchers.isNull(),
                        eq("UNMAPPED"), eq("CACHE"));
    }

    @Test
    @DisplayName("T312 职位标签重复导入幂等：已存在同岗位同标签不同重复写入")
    void t312_importRawTags_idempotent() throws Exception {
        Map<String, String> payload =
                validPayload("B公司", "Java开发工程师", "南京", "2026-11-01", "互联网");
        payload.put("jobTags", "Java、Spring");
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(row(2, payload)));
        when(taggingResultMapper.countImportedTag(anyLong(), eq("Java"), eq("技能"))).thenReturn(1);

        service.validateAndIngest(TASK_ID);

        ArgumentCaptor<JobTagEntity> tagCaptor = ArgumentCaptor.forClass(JobTagEntity.class);
        verify(taggingResultMapper, times(1)).insertJobTag(tagCaptor.capture());
        assertThat(tagCaptor.getValue().getTagName()).isEqualTo("Spring");
    }

    @Test
    @DisplayName("AC-55 校验入库完成：数据版本（任务编码）记入审计日志")
    void ac55_ingestRecordsDataVersionAudit() throws Exception {
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(
                row(2, validPayload("A公司", "Java开发工程师", "南京", "2026-11-01", "互联网"))));

        service.validateAndIngest(TASK_ID);

        verify(importAuditService).recordDataVersion(TASK_ID, "IMP-1", 1, 1);
    }

    @Test
    @DisplayName("AC-57 校验入库完成→状态分析中→投递打标任务（批次业务键=任务编码）")
    void ac57_ingestDispatchesTaggingTask() throws Exception {
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(
                row(2, validPayload("A公司", "Java开发工程师", "南京", "2026-11-01", "互联网"))));

        service.validateAndIngest(TASK_ID);

        org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(importTaskMapper,
                taggingDispatchService);
        inOrder.verify(importTaskMapper).updateStatus(TASK_ID, "ANALYZING", now);
        inOrder.verify(taggingDispatchService).dispatch(TASK_ID, "IMP-1", 1, 1);
    }

    @Test
    @DisplayName("AC-56 校验入库：文件行业优先，缺省取企业行业回填 industry_category；通过入正式表并转分析中")
    void ac56_validRows_industryFileFirstThenCompanyFallback() throws Exception {
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(
                row(2, validPayload("A公司", "Java开发工程师", "南京", "2026-11-01", "互联网")),
                row(3, validPayload("B公司", "测试工程师", "苏州", "2026-11-02", null))));
        when(importValidateMapper.findCompany("B公司"))
                .thenReturn(company(7L, "B公司", "制造业"));

        ImportValidateService.ValidationStats stats = service.validateAndIngest(TASK_ID);

        assertThat(stats).isEqualTo(
                new ImportValidateService.ValidationStats(2, 2, 2, 0, 0, 0));
        ArgumentCaptor<JobRecordEntity> captor = ArgumentCaptor.forClass(JobRecordEntity.class);
        verify(importValidateMapper, times(2)).insertJobRecord(captor.capture());
        List<JobRecordEntity> inserted = captor.getAllValues();
        assertThat(inserted.get(0).getIndustryCategory()).isEqualTo("互联网");
        assertThat(inserted.get(0).getCompanyId()).isEqualTo(9L);
        assertThat(inserted.get(0).getProvince()).isEqualTo("南京");
        assertThat(inserted.get(0).getPublishDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(inserted.get(1).getIndustryCategory()).isEqualTo("制造业");
        assertThat(inserted.get(1).getCompanyId()).isEqualTo(7L);
        verify(importTaskMapper).updateTempRecordValidation(TASK_ID, 2, "PASS", false, null);
        verify(importTaskMapper).updateStatus(TASK_ID, "ANALYZING", now);
    }

    @Test
    @DisplayName("AC-56 缺失必填字段/日期非法：留临时表标记废弃，不入正式表，统计计入缺失")
    void ac56_missingRequiredFields_discardedToTemp() throws Exception {
        Map<String, String> missing = new LinkedHashMap<>();
        missing.put("companyName", "C公司");
        missing.put("jobName", "前端开发");
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(
                row(2, missing),
                row(3, validPayload("A公司", "Java开发工程师", "南京", "2026/13/45", "互联网"))));

        ImportValidateService.ValidationStats stats = service.validateAndIngest(TASK_ID);

        assertThat(stats).isEqualTo(
                new ImportValidateService.ValidationStats(2, 0, 0, 0, 2, 2));
        verify(importTaskMapper).updateTempRecordValidation(eq(TASK_ID), eq(2), eq("FAIL"), eq(true),
                contains("缺失必填字段"));
        verify(importTaskMapper).updateTempRecordValidation(eq(TASK_ID), eq(2), eq("FAIL"), eq(true),
                contains("工作城市"));
        verify(importTaskMapper).updateTempRecordValidation(eq(TASK_ID), eq(3), eq("FAIL"), eq(true),
                contains("发布日期格式非法"));
        verify(importValidateMapper, never()).insertJobRecord(any());
    }

    @Test
    @DisplayName("AC-56 行业缺失且未确认（文件无、企业库无）：按必填缺失不得入库")
    void ac56_industryMissingAndUnconfirmed_notIngested() throws Exception {
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(
                row(2, validPayload("新公司", "Java开发工程师", "南京", "2026-11-01", null))));

        ImportValidateService.ValidationStats stats = service.validateAndIngest(TASK_ID);

        assertThat(stats).isEqualTo(
                new ImportValidateService.ValidationStats(1, 0, 0, 0, 1, 1));
        verify(importTaskMapper).updateTempRecordValidation(eq(TASK_ID), eq(2), eq("FAIL"), eq(true),
                contains("行业分类"));
        verify(importValidateMapper, never()).insertJobRecord(any());
        verify(importValidateMapper, never()).insertCompany(any());
    }

    @Test
    @DisplayName("AC-56 三字段重复命中仍入正式表：duplicate_flag=1 且 duplicate_of_id 指向先到记录（INV-01 不进统计）")
    void ac56_duplicateIngestedWithFlagAndPointer() throws Exception {
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(
                row(2, validPayload("南京云创", "Java 开发工程师", "南京", "2026-11-01", "互联网")),
                row(3, validPayload("南京云创", "JAVA  开发工程师", "南京", "2026-11-01", "互联网"))));
        when(importValidateMapper.findCompany("南京云创"))
                .thenReturn(company(5L, "南京云创", "互联网"));

        ImportValidateService.ValidationStats stats = service.validateAndIngest(TASK_ID);

        assertThat(stats).isEqualTo(
                new ImportValidateService.ValidationStats(2, 2, 1, 1, 0, 0));
        ArgumentCaptor<JobRecordEntity> captor = ArgumentCaptor.forClass(JobRecordEntity.class);
        verify(importValidateMapper, times(2)).insertJobRecord(captor.capture());
        List<JobRecordEntity> inserted = captor.getAllValues();
        assertThat(inserted.get(0).isDuplicateFlag()).isFalse();
        assertThat(inserted.get(0).getDuplicateOfId()).isNull();
        assertThat(inserted.get(1).isDuplicateFlag()).isTrue();
        assertThat(inserted.get(1).getDuplicateOfId()).isEqualTo(inserted.get(0).getId());
    }

    @Test
    @DisplayName("AC-06 三字段判重：同公司同岗位不同工作城市不判重")
    void ac06_sameCompanyAndJobDifferentCity_notDuplicate() throws Exception {
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(
                row(2, validPayload("南京云创", "Java 开发工程师", "南京", "2026-11-01", "互联网")),
                row(3, validPayload("南京云创", "Java 开发工程师", "苏州", "2026-11-01", "互联网"))));
        when(importValidateMapper.findCompany("南京云创"))
                .thenReturn(company(5L, "南京云创", "互联网"));

        ImportValidateService.ValidationStats stats = service.validateAndIngest(TASK_ID);

        assertThat(stats).isEqualTo(
                new ImportValidateService.ValidationStats(2, 2, 2, 0, 0, 0));
        ArgumentCaptor<JobRecordEntity> captor = ArgumentCaptor.forClass(JobRecordEntity.class);
        verify(importValidateMapper, times(2)).insertJobRecord(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(record ->
                assertThat(record.isDuplicateFlag()).isFalse());
    }

    @Test
    @DisplayName("AC-05 开始数据校验：待处理→已处理→校验入库（保存映射不触发）")
    void ac05_validateTransitionsAndIngests() throws Exception {
        ImportTaskMapper.TaskSummary pending = new ImportTaskMapper.TaskSummary(
                TASK_ID, "IMP-1", "jobs.csv", "/tmp/jobs.csv", 24L, 1, "PENDING");
        ImportTaskMapper.TaskSummary processed = new ImportTaskMapper.TaskSummary(
                TASK_ID, "IMP-1", "jobs.csv", "/tmp/jobs.csv", 24L, 1, "PROCESSED");
        when(importTaskMapper.findTaskById(TASK_ID)).thenReturn(pending, processed);
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(
                row(2, validPayload("A公司", "Java开发工程师", "南京", "2026-11-01", "互联网"))));

        ImportValidateService.ValidationStats stats = service.validate(TASK_ID);

        assertThat(stats.validRecords()).isEqualTo(1);
        verify(importTaskMapper).updateStatus(TASK_ID, "PROCESSED", now);
        verify(importTaskMapper).updateStatus(TASK_ID, "ANALYZING", now);
    }

    @Test
    @DisplayName("AC-56 附加字段按原文保留可空（年龄/语言/职位类型/专业/性别/招聘需求）；技能要求为必填映射字段")
    void ac56_optionalFieldsPreserved() throws Exception {
        Map<String, String> payload =
                validPayload("A公司", "Java开发工程师", "南京", "2026-11-01", "互联网");
        payload.put("salary", "10-15K");
        payload.put("jd", "负责后端服务开发");
        payload.put("educationRequirement", "本科");
        payload.put("workExperience", "3-5年");
        payload.put("ageRequirement", "25-35");
        payload.put("languageRequirement", "英语");
        payload.put("jobType", "全职");
        payload.put("majorRequirement", "计算机相关");
        payload.put("genderRequirement", "不限");
        payload.put("recruitmentReq", "急招");
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(row(2, payload)));

        service.validateAndIngest(TASK_ID);

        ArgumentCaptor<JobRecordEntity> captor = ArgumentCaptor.forClass(JobRecordEntity.class);
        verify(importValidateMapper).insertJobRecord(captor.capture());
        JobRecordEntity record = captor.getValue();
        assertThat(record.getSalaryRaw()).isEqualTo("10-15K");
        assertThat(record.getJobText()).isEqualTo("负责后端服务开发");
        assertThat(record.getEducationRequirement()).isEqualTo("本科");
        assertThat(record.getWorkExperience()).isEqualTo("3-5年");
        assertThat(record.getAgeRequirement()).isEqualTo("25-35");
        assertThat(record.getLanguageRequirement()).isEqualTo("英语");
        assertThat(record.getJobType()).isEqualTo("全职");
        assertThat(record.getMajorRequirement()).isEqualTo("计算机相关");
        assertThat(record.getGenderRequirement()).isEqualTo("不限");
        assertThat(record.getRecruitmentReq()).isEqualTo("急招");
    }

    @Test
    @DisplayName("AC-56 零有效记录批次：不投递空打标任务，经分析中直接完成，缺失原因显式记录")
    void ac56_zeroValidRecords_completesWithoutTaggingDispatch() throws Exception {
        Map<String, String> missingDate = new LinkedHashMap<>();
        missingDate.put("companyName", "D公司");
        missingDate.put("jobName", "测试工程师");
        missingDate.put("workLocation", "南京");
        missingDate.put("industry", "互联网");
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(row(2, missingDate)));

        ImportValidateService.ValidationStats stats = service.validateAndIngest(TASK_ID);

        assertThat(stats).isEqualTo(
                new ImportValidateService.ValidationStats(1, 0, 0, 0, 1, 1));
        verify(importValidateMapper, never()).insertJobRecord(any());
        verify(taggingDispatchService, never()).dispatch(anyLong(), anyString(), anyInt(), anyInt());
        verify(importTaskMapper).updateStatus(TASK_ID, "ANALYZING", now);
        verify(importTaskMapper).markTaggingCompleted("IMP-1", now);
        verify(importTaskMapper).updateTempRecordValidation(eq(TASK_ID), eq(2), eq("FAIL"), eq(true),
                contains("发布日期"));
    }

    @Test
    @DisplayName("AC-56 系统级失败显式抛出：任务状态不变（事务整体回滚，不产生部分入库）")
    void ac56_systemFailure_noPartialIngestAndNoStatusChange() throws Exception {
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(
                row(2, validPayload("A公司", "Java开发工程师", "南京", "2026-11-01", "互联网"))));
        doThrow(new ApiException(ErrorCode.INTERNAL_ERROR, "数据库不可用"))
                .when(importValidateMapper).insertJobRecord(any());

        assertThatThrownBy(() -> service.validateAndIngest(TASK_ID))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("数据库不可用");
        verify(importTaskMapper, never()).updateStatus(anyLong(), anyString(), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("AC-56 非已处理任务不可校验入库：按状态机显式 409")
    void ac56_nonProcessedTask_rejected() {
        when(importTaskMapper.findTaskById(TASK_ID)).thenReturn(new ImportTaskMapper.TaskSummary(
                TASK_ID, "IMP-1", "jobs.csv", "/tmp/jobs.csv", 24L, 1, "PENDING"));

        assertThatThrownBy(() -> service.validateAndIngest(TASK_ID))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        verify(importTaskMapper, never()).listTempRecordPage(eq(TASK_ID), anyInt(), anyInt());
    }

    @Test
    @DisplayName("AC-95 校验入库写入溯源三要素：来源渠道取任务渠道、采集导入时间取入库时间、原始链接取原文列")
    void ac95_ingestWritesTraceability() throws Exception {
        Map<String, String> payload =
                validPayload("A公司", "Java开发工程师", "南京", "2026-11-01", "互联网");
        payload.put("sourceUrl", "https://example.com/job/1");
        when(importTaskMapper.findSourceChannel(TASK_ID)).thenReturn("人工导入");
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(row(2, payload)));

        service.validateAndIngest(TASK_ID);

        ArgumentCaptor<JobRecordEntity> captor = ArgumentCaptor.forClass(JobRecordEntity.class);
        verify(importValidateMapper).insertJobRecord(captor.capture());
        JobRecordEntity record = captor.getValue();
        assertThat(record.getSourceChannel()).isEqualTo("人工导入");
        assertThat(record.getCollectedAt()).isEqualTo(now);
        assertThat(record.getSourceUrl()).isEqualTo("https://example.com/job/1");
    }

    @Test
    @DisplayName("REQ-04 D 表联系人/区域/地址/福利入库；省份优先取来源字段")
    void multisourceFieldsArePersisted() throws Exception {
        Map<String, String> payload =
                validPayload("苏州云创", "测试工程师", "苏州", "2026-11-02", "互联网");
        payload.put("province", "江苏省");
        payload.put("district", "工业园区");
        payload.put("workAddress", "星湖街 1 号");
        payload.put("benefits", "五险一金");
        payload.put("contactName", "张老师");
        payload.put("contactPhone", "13800000000");
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(row(2, payload)));

        service.validateAndIngest(TASK_ID);

        ArgumentCaptor<JobRecordEntity> captor = ArgumentCaptor.forClass(JobRecordEntity.class);
        verify(importValidateMapper).insertJobRecord(captor.capture());
        JobRecordEntity record = captor.getValue();
        assertThat(record.getProvince()).isEqualTo("江苏省");
        assertThat(record.getDistrict()).isEqualTo("工业园区");
        assertThat(record.getWorkAddress()).isEqualTo("星湖街 1 号");
        assertThat(record.getBenefits()).isEqualTo("五险一金");
        assertThat(record.getContactName()).isEqualTo("张老师");
        assertThat(record.getContactPhone()).isEqualTo("13800000000");
    }

    @Test
    @DisplayName("REQ-04 发布日期支持 yyyy年M月d日 与日期时间格式")
    void publishDateSupportsChineseAndDateTimeFormats() throws Exception {
        Map<String, String> chinese =
                validPayload("南京云创", "Java开发", "南京", "2026年11月6日", "互联网");
        Map<String, String> dateTime =
                validPayload("苏州云创", "测试工程师", "苏州", "2026-11-07 09:30:00", "互联网");
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(
                List.of(row(2, chinese), row(3, dateTime)));

        service.validateAndIngest(TASK_ID);

        ArgumentCaptor<JobRecordEntity> captor = ArgumentCaptor.forClass(JobRecordEntity.class);
        verify(importValidateMapper, times(2)).insertJobRecord(captor.capture());
        assertThat(captor.getAllValues().get(0).getPublishDate())
                .isEqualTo(LocalDate.of(2026, 11, 6));
        assertThat(captor.getAllValues().get(1).getPublishDate())
                .isEqualTo(LocalDate.of(2026, 11, 7));
    }

    @Test
    @DisplayName("AC-93 增量更新按唯一键判重：同公司同岗位同地点仅首条有效，后续标记重复不重复入库")
    void ac93_incrementalDuplicateByUniqueKey() throws Exception {
        Map<String, String> first =
                validPayload("增量公司", "Java开发工程师", "南京", "2026-11-01", "互联网");
        Map<String, String> duplicate =
                validPayload("增量公司", "Java开发工程师", "南京", "2026-11-01", "互联网");
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt()))
                .thenReturn(List.of(row(2, first), row(3, duplicate)));

        ImportValidateService.ValidationStats stats = service.validateAndIngest(TASK_ID);

        assertThat(stats).isEqualTo(
                new ImportValidateService.ValidationStats(2, 2, 1, 1, 0, 0));
        ArgumentCaptor<JobRecordEntity> captor = ArgumentCaptor.forClass(JobRecordEntity.class);
        verify(importValidateMapper, times(2)).insertJobRecord(captor.capture());
        List<JobRecordEntity> records = captor.getAllValues();
        assertThat(records.get(0).isDuplicateFlag()).isFalse();
        assertThat(records.get(0).getDuplicateOfId()).isNull();
        assertThat(records.get(1).isDuplicateFlag()).isTrue();
        assertThat(records.get(1).getDuplicateOfId()).isEqualTo(records.get(0).getId());
    }

    @Test
    @DisplayName("AC-94 校验入库接入清洗规则执行：按重复/异常薪资/日期格式计数写台账")
    void ac94_ingestExecutesCleanRules() throws Exception {
        Map<String, String> first =
                validPayload("南京云创", "Java 开发工程师", "南京", "2026/11/01", "互联网");
        first.put("salary", "10-15K");
        Map<String, String> duplicate =
                validPayload("南京云创", "JAVA  开发工程师", "南京", "2026/11/01", "互联网");
        duplicate.put("salary", "10-15K");
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(
                row(2, first), row(3, duplicate)));
        when(importValidateMapper.findCompany("南京云创"))
                .thenReturn(company(5L, "南京云创", "互联网"));

        service.validateAndIngest(TASK_ID);

        verify(qualityRuleExecutor).execute("IMP-1",
                new QualityRuleExecutor.Counters(1, 0, 0, 2));
    }

    @Test
    @DisplayName("REQ-04 A~G 扩展字段入库：岗位侧 8 项原文保留，公司侧简介/规模/地址按企业维度写入")
    void extendedSourceFieldsArePersisted() throws Exception {
        Map<String, String> payload =
                validPayload("常州云创", "前端开发", "常州", "2026-11-05", "互联网");
        payload.put("jobStatus", "在招");
        payload.put("jobTags", "Java、Spring");
        payload.put("department", "研发部");
        payload.put("subordinateCount", "10人");
        payload.put("relatedCompanyName", "常州云创科技");
        payload.put("hrAgencyInfo", "某人力资源公司");
        payload.put("hrAgencyCert", "已认证");
        payload.put("agencyRelationCert", "A类");
        payload.put("companyIntro", "专注软件服务");
        payload.put("companyScale", "100人");
        payload.put("companyAddress", "常州新北区");
        when(importTaskMapper.listTempRecordPage(eq(TASK_ID), anyInt(), anyInt())).thenReturn(List.of(row(2, payload)));

        service.validateAndIngest(TASK_ID);

        ArgumentCaptor<JobRecordEntity> recordCaptor = ArgumentCaptor.forClass(JobRecordEntity.class);
        verify(importValidateMapper).insertJobRecord(recordCaptor.capture());
        JobRecordEntity record = recordCaptor.getValue();
        assertThat(record.getJobStatus()).isEqualTo("在招");
        assertThat(record.getJobTags()).isEqualTo("Java、Spring");
        assertThat(record.getDepartment()).isEqualTo("研发部");
        assertThat(record.getSubordinateCount()).isEqualTo("10人");
        assertThat(record.getRelatedCompanyName()).isEqualTo("常州云创科技");
        assertThat(record.getHrAgencyInfo()).isEqualTo("某人力资源公司");
        assertThat(record.getHrAgencyCert()).isEqualTo("已认证");
        assertThat(record.getAgencyRelationCert()).isEqualTo("A类");

        ArgumentCaptor<CompanyRef> companyCaptor = ArgumentCaptor.forClass(CompanyRef.class);
        verify(importValidateMapper).insertCompany(companyCaptor.capture());
        CompanyRef company = companyCaptor.getValue();
        assertThat(company.getCompanyIntro()).isEqualTo("专注软件服务");
        assertThat(company.getCompanyScale()).isEqualTo("100人");
        assertThat(company.getCompanyAddress()).isEqualTo("常州新北区");
    }

    @Test
    @DisplayName("AC-87 大文件分批未完成：校验入库显式 409，不读取临时记录")
    void ac87_largeFileNotReady_rejected() {
        when(importTaskMapper.findBatchStatus(TASK_ID)).thenReturn("RUNNING");

        assertThatThrownBy(() -> service.validateAndIngest(TASK_ID))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT))
                .hasMessageContaining("大文件分批");
        verify(importTaskMapper, never()).listTempRecordPage(anyLong(), anyInt(), anyInt());
    }

    private static Map<String, String> validPayload(String companyName, String jobName,
                                                    String workLocation, String publishDate,
                                                    String industry) {
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("companyName", companyName);
        payload.put("jobName", jobName);
        payload.put("workLocation", workLocation);
        payload.put("publishDate", publishDate);
        payload.put("industry", industry);
        payload.put("skillRequirement", "Java,Spring");
        return payload;
    }

    private ImportTaskMapper.TempRecordRow row(int rowNo, Map<String, String> payload)
            throws JsonProcessingException {
        return new ImportTaskMapper.TempRecordRow(rowNo, objectMapper.writeValueAsString(payload));
    }

    private static CompanyRef company(Long id, String companyName, String industry) {
        CompanyRef company = new CompanyRef();
        company.setId(id);
        company.setCompanyName(companyName);
        company.setIndustry(industry);
        return company;
    }
}
