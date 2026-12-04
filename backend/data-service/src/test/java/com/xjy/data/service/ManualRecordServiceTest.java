package com.xjy.data.service;

import com.xjy.data.mapper.ImportValidateMapper;
import com.xjy.data.mapper.ManualRecordMapper;
import com.xjy.data.model.CompanyRef;
import com.xjy.data.model.JobRecordEntity;
import com.xjy.data.model.ManualRecordCommand;
import com.xjy.data.model.RecordVO;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T292：手工补录测试（AC-93、AC-95）。
 * 依据：spec.md#REQ-75、REQ-04/05、AC-93、AC-95（v2.24）；db-design.md#TABLE-16（H-12/H-17）。
 */
class ManualRecordServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final ImportValidateMapper importValidateMapper = mock(ImportValidateMapper.class);
    private final ManualRecordMapper manualRecordMapper = mock(ManualRecordMapper.class);
    private final TaggingDispatchService taggingDispatchService = mock(TaggingDispatchService.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-28T02:30:00Z"), ZONE);
    private ManualRecordService service;

    @BeforeEach
    void setUp() {
        service = new ManualRecordService(importValidateMapper, manualRecordMapper,
                taggingDispatchService, clock);
    }

    @Test
    @DisplayName("AC-95 手工补录成功：岗位记录含来源渠道/采集导入时间/原始链接，无导入批次并进入打标链路")
    void ac95_createManualRecordWithTraceability() {
        when(importValidateMapper.findCompany("南京星辰科技有限公司")).thenReturn(null);
        doAnswer(invocation -> {
            ((CompanyRef) invocation.getArgument(0)).setId(11L);
            return 1;
        }).when(importValidateMapper).insertCompany(any(CompanyRef.class));
        doAnswer(invocation -> {
            ((JobRecordEntity) invocation.getArgument(0)).setId(101L);
            return 1;
        }).when(manualRecordMapper).insertManualRecord(any(JobRecordEntity.class));

        RecordVO created = service.create(command("软件和信息技术服务业"));

        assertThat(created.id()).isEqualTo(101L);
        assertThat(created.taskId()).isNull();
        assertThat(created.sourceChannel()).isEqualTo("BOSS直聘");
        assertThat(created.sourceUrl()).isEqualTo("https://www.zhipin.com/job_detail/abc.html");
        assertThat(created.collectedAt()).isEqualTo(LocalDateTime.of(2026, 11, 28, 10, 30));
        assertThat(created.industryCategory()).isEqualTo("软件和信息技术服务业");

        ArgumentCaptor<JobRecordEntity> captor = ArgumentCaptor.forClass(JobRecordEntity.class);
        verify(manualRecordMapper).insertManualRecord(captor.capture());
        JobRecordEntity entity = captor.getValue();
        assertThat(entity.getTaskId()).isNull();
        assertThat(entity.getCompanyId()).isEqualTo(11L);
        assertThat(entity.getCompanyName()).isEqualTo("南京星辰科技有限公司");
        assertThat(entity.getJobName()).isEqualTo("Java 开发工程师");
        assertThat(entity.getWorkCity()).isEqualTo("南京");
        assertThat(entity.getPublishDate()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(entity.getSalaryRaw()).isEqualTo("15-25K");
        assertThat(entity.getJobText()).isEqualTo("熟悉 Java、Spring Boot 与 AI 协同开发工具");
        assertThat(entity.getSourceChannel()).isEqualTo("BOSS直聘");
        assertThat(entity.getCollectedAt()).isEqualTo(LocalDateTime.of(2026, 11, 28, 10, 30));
        assertThat(entity.getSourceUrl()).isEqualTo("https://www.zhipin.com/job_detail/abc.html");
        assertThat(entity.isDuplicateFlag()).isFalse();

        verify(taggingDispatchService).dispatchManual(101L, "BOSS直聘");
    }

    @Test
    @DisplayName("AC-95 急填校验：公司名称/岗位名称/工作地点/发布日期缺失显式拒绝且不落库")
    void ac95_requiredFieldsRejected() {
        assertRejected(commandWith(null, "Java 开发工程师", "南京", "2026-11-20"),
                "公司名称");
        assertRejected(commandWith("南京星辰科技有限公司", " ", "南京", "2026-11-20"),
                "岗位名称");
        assertRejected(commandWith("南京星辰科技有限公司", "Java 开发工程师", null, "2026-11-20"),
                "工作地点");
        assertRejected(commandWith("南京星辰科技有限公司", "Java 开发工程师", "南京", ""),
                "发布日期");

        verify(manualRecordMapper, never()).insertManualRecord(any(JobRecordEntity.class));
        verify(taggingDispatchService, never()).dispatchManual(anyLong(), any(String.class));
    }

    @Test
    @DisplayName("AC-95 手工补录强制来源渠道与原始链接：缺失显式拒绝")
    void ac95_sourceChannelAndSourceUrlRequired() {
        ManualRecordCommand noChannel = new ManualRecordCommand("南京星辰科技有限公司",
                "Java 开发工程师", "南京", "2026-11-20", " ", "https://example.com/a",
                "软件和信息技术服务业", null, null, null, null, null, null, null, null, null, null, null);
        assertRejected(noChannel, "来源渠道");

        ManualRecordCommand noUrl = new ManualRecordCommand("南京星辰科技有限公司",
                "Java 开发工程师", "南京", "2026-11-20", "BOSS直聘", "",
                "软件和信息技术服务业", null, null, null, null, null, null, null, null, null, null, null);
        assertRejected(noUrl, "原始链接");

        verify(manualRecordMapper, never()).insertManualRecord(any(JobRecordEntity.class));
    }

    @Test
    @DisplayName("AC-93 行业按企业已有行业匹配：未提供行业时取企业行业，无需人工确认")
    void ac93_industryMatchedFromCompany() {
        when(importValidateMapper.findCompany("南京星辰科技有限公司")).thenReturn(company(11L, "软件和信息技术服务业"));
        doAnswer(invocation -> {
            ((JobRecordEntity) invocation.getArgument(0)).setId(102L);
            return 1;
        }).when(manualRecordMapper).insertManualRecord(any(JobRecordEntity.class));

        RecordVO created = service.create(command(null));

        assertThat(created.industryCategory()).isEqualTo("软件和信息技术服务业");
        verify(importValidateMapper, never()).insertCompany(any(CompanyRef.class));
    }

    @Test
    @DisplayName("AC-93 行业未匹配需人工确认：企业不存在且未提供行业时显式拒绝")
    void ac93_industryUnmatchedRequiresConfirmation() {
        when(importValidateMapper.findCompany("南京星辰科技有限公司")).thenReturn(null);

        assertThatThrownBy(() -> service.create(command(null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("行业")
                .satisfies(error -> assertThat(((ApiException) error).getErrorCode())
                        .isEqualTo(ErrorCode.PARAM_INVALID));

        when(importValidateMapper.findCompany("南京星辰科技有限公司")).thenReturn(company(11L, null));
        assertThatThrownBy(() -> service.create(command(null)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("行业");

        verify(manualRecordMapper, never()).insertManualRecord(any(JobRecordEntity.class));
    }

    @Test
    @DisplayName("AC-93 人工确认行业回写企业：企业已存在但缺行业时补写企业行业")
    void ac93_confirmedIndustryWrittenBackToCompany() {
        when(importValidateMapper.findCompany("南京星辰科技有限公司")).thenReturn(company(11L, null));
        doAnswer(invocation -> {
            ((JobRecordEntity) invocation.getArgument(0)).setId(103L);
            return 1;
        }).when(manualRecordMapper).insertManualRecord(any(JobRecordEntity.class));

        RecordVO created = service.create(command("软件和信息技术服务业"));

        assertThat(created.industryCategory()).isEqualTo("软件和信息技术服务业");
        ArgumentCaptor<CompanyRef> captor = ArgumentCaptor.forClass(CompanyRef.class);
        verify(importValidateMapper).insertCompany(captor.capture());
        assertThat(captor.getValue().getCompanyName()).isEqualTo("南京星辰科技有限公司");
        assertThat(captor.getValue().getIndustry()).isEqualTo("软件和信息技术服务业");
    }

    @Test
    @DisplayName("AC-95 技能要求可空：未提供岗位描述与技能时仍可补录，技能交由 AI 抽取")
    void ac95_skillRequirementOptional() {
        when(importValidateMapper.findCompany("南京星辰科技有限公司")).thenReturn(null);
        doAnswer(invocation -> {
            ((CompanyRef) invocation.getArgument(0)).setId(11L);
            return 1;
        }).when(importValidateMapper).insertCompany(any(CompanyRef.class));
        doAnswer(invocation -> {
            ((JobRecordEntity) invocation.getArgument(0)).setId(104L);
            return 1;
        }).when(manualRecordMapper).insertManualRecord(any(JobRecordEntity.class));
        ManualRecordCommand noJd = new ManualRecordCommand("南京星辰科技有限公司", "Java 开发工程师",
                "南京", "2026-11-20", "BOSS直聘", "https://www.zhipin.com/job_detail/abc.html",
                "软件和信息技术服务业", null, null, null, null, null, null, null, null, null, null, null);

        RecordVO created = service.create(noJd);

        assertThat(created.id()).isEqualTo(104L);
        verify(taggingDispatchService).dispatchManual(104L, "BOSS直聘");
    }

    @Test
    @DisplayName("AC-93 发布日期格式非法：显式拒绝，不落库")
    void ac93_invalidPublishDateRejected() {
        assertRejected(commandWith("南京星辰科技有限公司", "Java 开发工程师", "南京", "2026/13/40"),
                "发布日期");

        verify(manualRecordMapper, never()).insertManualRecord(any(JobRecordEntity.class));
    }

    @Test
    @DisplayName("AC-95 主键回填失败：显式抛出异常，不静默成功")
    void ac95_missingGeneratedIdFails() {
        when(importValidateMapper.findCompany("南京星辰科技有限公司")).thenReturn(null);
        doAnswer(invocation -> {
            ((CompanyRef) invocation.getArgument(0)).setId(11L);
            return 1;
        }).when(importValidateMapper).insertCompany(any(CompanyRef.class));

        assertThatThrownBy(() -> service.create(command("软件和信息技术服务业")))
                .isInstanceOf(IllegalStateException.class);

        verify(taggingDispatchService, never()).dispatchManual(anyLong(), any(String.class));
    }

    private ManualRecordCommand command(String industry) {
        return new ManualRecordCommand("南京星辰科技有限公司", "Java 开发工程师", "南京", "2026-11-20",
                "BOSS直聘", "https://www.zhipin.com/job_detail/abc.html", industry,
                "15-25K", "熟悉 Java、Spring Boot 与 AI 协同开发工具", "本科", "3-5 年",
                null, null, "全职", "软件工程", null, null, null);
    }

    private ManualRecordCommand commandWith(String companyName, String jobName, String workLocation,
                                            String publishDate) {
        return new ManualRecordCommand(companyName, jobName, workLocation, publishDate,
                "BOSS直聘", "https://www.zhipin.com/job_detail/abc.html",
                "软件和信息技术服务业", null, null, null, null, null, null, null, null, null, null, null);
    }

    private void assertRejected(ManualRecordCommand command, String expectedMessage) {
        assertThatThrownBy(() -> service.create(command))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining(expectedMessage)
                .satisfies(error -> assertThat(((ApiException) error).getErrorCode())
                        .isEqualTo(ErrorCode.PARAM_INVALID));
    }

    private static CompanyRef company(Long id, String industry) {
        CompanyRef company = new CompanyRef();
        company.setId(id);
        company.setCompanyName("南京星辰科技有限公司");
        company.setIndustry(industry);
        return company;
    }
}
