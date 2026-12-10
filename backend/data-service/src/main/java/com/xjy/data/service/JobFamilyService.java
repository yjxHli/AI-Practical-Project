package com.xjy.data.service;

import com.xjy.data.mapper.JobRecordMapper;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Set;

/**
 * 岗位族人工校正：仅开放岗位族写入口（INV-04 例外），校正后以人工结果为准；
 * AI 协同/软数智云标记不在本服务内暴露任何写方法。
 * Implements: spec.md#REQ-11、AC-13、INV-04；plan.md#3.2 /api/v1/data/records/{id}/job-family。
 */
@Service
public class JobFamilyService {

    private static final Set<String> JOB_FAMILIES =
            Set.of("SOFTWARE_RD", "DATA_AI", "TEST_OPS", "PRODUCT_DESIGN");

    private final JobRecordMapper jobRecordMapper;

    public JobFamilyService(JobRecordMapper jobRecordMapper) {
        this.jobRecordMapper = jobRecordMapper;
    }

    public void correct(long id, String jobFamily) {
        if (id <= 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "记录主键非法: " + id);
        }
        if (jobFamily == null || jobFamily.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "岗位族不能为空");
        }
        String normalized = jobFamily.trim().toUpperCase(Locale.ROOT);
        if (!JOB_FAMILIES.contains(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "岗位族非法（仅 SOFTWARE_RD/DATA_AI/TEST_OPS/PRODUCT_DESIGN）：" + jobFamily);
        }
        if (jobRecordMapper.findQualityRow(id) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "岗位记录不存在: " + id);
        }
        if (jobRecordMapper.updateJobFamily(id, normalized) != 1) {
            throw new ApiException(ErrorCode.CONFLICT, "岗位族校正失败: " + id);
        }
    }
}
