package com.xjy.data.service;

import com.xjy.data.mapper.JobRecordMapper;
import com.xjy.data.model.JobRecordEntity;
import com.xjy.data.model.RecordUpdateCmd;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * T137：数据质量管理测试（编辑/删除记录、取消/重新标记重复、维护操作留痕口径）。
 * Implements: spec.md#REQ-57、AC-59、INV-01；plan.md#3.2 /api/v1/data/records/**。
 */
class DataQualityServiceTest {

    private final JobRecordMapper jobRecordMapper = mock(JobRecordMapper.class);
    private DataQualityService service;

    @BeforeEach
    void setUp() {
        service = new DataQualityService(jobRecordMapper);
    }

    @Test
    @DisplayName("AC-59 编辑记录：按命令更新可编辑字段（必填校验通过、发布日期解析）")
    void ac59_editRecord_updatesEditableFields() {
        when(jobRecordMapper.findQualityRow(9L)).thenReturn(row(9L, false, null, "南京云创", "Java 开发工程师"));
        when(jobRecordMapper.updateEditableFields(any(JobRecordEntity.class))).thenReturn(1);

        service.update(9L, command(" 南京云创 ", " Java 开发工程师 ", " 南京 ", "2026/11/20"));

        ArgumentCaptor<JobRecordEntity> captor = ArgumentCaptor.forClass(JobRecordEntity.class);
        verify(jobRecordMapper).updateEditableFields(captor.capture());
        JobRecordEntity updated = captor.getValue();
        assertThat(updated.getId()).isEqualTo(9L);
        assertThat(updated.getCompanyName()).isEqualTo("南京云创");
        assertThat(updated.getJobName()).isEqualTo("Java 开发工程师");
        assertThat(updated.getWorkCity()).isEqualTo("南京");
        assertThat(updated.getProvince()).isEqualTo("南京");
        assertThat(updated.getPublishDate()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(updated.getIndustryCategory()).isEqualTo("软件");
    }

    @Test
    @DisplayName("AC-59 编辑记录：记录不存在显式 404，不落库")
    void ac59_editMissingRecord_notFound() {
        when(jobRecordMapper.findQualityRow(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.update(9L, command("南京云创", "Java 开发工程师", "南京", "2026-11-20")))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        verify(jobRecordMapper, never()).updateEditableFields(any());
    }

    @Test
    @DisplayName("AC-59 编辑记录：缺失必填字段显式 400，不查库不落库")
    void ac59_editMissingRequiredField_rejected() {
        assertThatThrownBy(() -> service.update(9L, command(" ", "Java 开发工程师", "南京", "2026-11-20")))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> {
                            assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID);
                            assertThat(ex.getMessage()).contains("公司名称");
                        });
        verifyNoInteractions(jobRecordMapper);
    }

    @Test
    @DisplayName("AC-59 编辑记录：发布日期格式非法显式 400")
    void ac59_editInvalidPublishDate_rejected() {
        assertThatThrownBy(() -> service.update(9L, command("南京云创", "Java 开发工程师", "南京", "2026-13-40")))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verifyNoInteractions(jobRecordMapper);
    }

    @Test
    @DisplayName("AC-59 删除记录：物理删除正式表记录")
    void ac59_deleteRecord_removesRecord() {
        when(jobRecordMapper.findQualityRow(9L)).thenReturn(row(9L, false, null, "南京云创", "Java 开发工程师"));
        when(jobRecordMapper.deleteById(9L)).thenReturn(1);

        service.delete(9L);

        verify(jobRecordMapper).deleteById(9L);
    }

    @Test
    @DisplayName("AC-59 删除记录：记录不存在显式 404，不删除")
    void ac59_deleteMissingRecord_notFound() {
        when(jobRecordMapper.findQualityRow(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.delete(9L))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        verify(jobRecordMapper, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("AC-59 取消重复标记：duplicate_flag 置 0 并清除指向，该记录重新进入统计（INV-01 统计仅取 duplicate_flag=0）")
    void ac59_unmarkDuplicate_recordReentersStatistics() {
        when(jobRecordMapper.findQualityRow(9L)).thenReturn(row(9L, true, 3L, "南京云创", "Java 开发工程师"));
        when(jobRecordMapper.updateDuplicateFlag(9L, false, null)).thenReturn(1);

        service.setDuplicate(9L, false);

        verify(jobRecordMapper).updateDuplicateFlag(9L, false, null);
    }

    @Test
    @DisplayName("AC-59 重新标记重复：按归一后公司+岗位匹配先到有效记录并写入 duplicate_of_id（CK-05）")
    void ac59_markDuplicate_pointsToExistingActiveRecord() {
        when(jobRecordMapper.findQualityRow(9L))
                .thenReturn(row(9L, false, null, " 南京云创 ", "JAVA   开发工程师"));
        when(jobRecordMapper.findActiveCounterparts("南京云创", 9L)).thenReturn(List.of(
                new JobRecordMapper.ActiveCounterpart(3L, "南京云创", "Java 开发工程师", "南京")));
        when(jobRecordMapper.updateDuplicateFlag(9L, true, 3L)).thenReturn(1);

        service.setDuplicate(9L, true);

        verify(jobRecordMapper).updateDuplicateFlag(9L, true, 3L);
    }

    @Test
    @DisplayName("AC-59 重新标记重复：无先到有效记录显式 409（CK-05 要求 duplicate_of_id 非空）")
    void ac59_markDuplicateWithoutActiveCounterpart_conflict() {
        when(jobRecordMapper.findQualityRow(9L))
                .thenReturn(row(9L, false, null, "南京云创", "Java 开发工程师"));
        when(jobRecordMapper.findActiveCounterparts("南京云创", 9L)).thenReturn(List.of());

        assertThatThrownBy(() -> service.setDuplicate(9L, true))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        verify(jobRecordMapper, never()).updateDuplicateFlag(anyLong(), anyBoolean(), any());
    }

    @Test
    @DisplayName("AC-59 维护记录不存在：显式 404，不更新重复标记")
    void ac59_setDuplicateMissingRecord_notFound() {
        when(jobRecordMapper.findQualityRow(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.setDuplicate(9L, false))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        verify(jobRecordMapper, never()).updateDuplicateFlag(anyLong(), anyBoolean(), any());
    }

    @Test
    @DisplayName("AC-59 记录主键非法：显式 400，不查库")
    void ac59_invalidRecordId_rejected() {
        assertThatThrownBy(() -> service.delete(0L))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verifyNoInteractions(jobRecordMapper);
    }

    private static JobRecordMapper.QualityRow row(long id, boolean duplicateFlag, Long duplicateOfId,
                                                  String companyName, String jobName) {
        return new JobRecordMapper.QualityRow(id, duplicateFlag, duplicateOfId, companyName, jobName,
                "南京");
    }

    private static RecordUpdateCmd command(String companyName, String jobName, String workLocation,
                                           String publishDate) {
        return new RecordUpdateCmd(companyName, jobName, workLocation, publishDate, "软件",
                "20-30K", "负责 Java 后端开发", "本科", "3-5 年", null, null, null, null, null,
                null, null);
    }
}
