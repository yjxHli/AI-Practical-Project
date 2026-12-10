package com.xjy.data.service;

import com.xjy.data.mapper.FilterOptionMapper;
import com.xjy.data.model.FilterOptionsVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 筛选枚举服务测试：区域/行业取正式数据去重值，岗位族固定四类。
 * Implements: spec.md#REQ-12、REQ-39；plan.md#3.2 `/api/v1/dashboard/filter-options`。
 */
@DisplayName("FilterOptionService 筛选枚举（REQ-12/REQ-39）")
class FilterOptionServiceTest {

    private final FilterOptionMapper filterOptionMapper = mock(FilterOptionMapper.class);
    private final FilterOptionService service = new FilterOptionService(filterOptionMapper);

    @Test
    @DisplayName("REQ-12 返回去重城市/行业与固定四类岗位族")
    void options_returnDictionaryFromDatabaseAndFixedJobFamilies() {
        when(filterOptionMapper.listRegions()).thenReturn(List.of("上海市", "南京市"));
        when(filterOptionMapper.listIndustries()).thenReturn(List.of("互联网", "计算机软件"));

        FilterOptionsVO options = service.options();

        assertThat(options.regions()).containsExactly("上海市", "南京市");
        assertThat(options.industries()).containsExactly("互联网", "计算机软件");
        assertThat(options.jobFamilies()).extracting(FilterOptionsVO.JobFamilyOption::value)
                .containsExactly("SOFTWARE_RD", "DATA_AI", "TEST_OPS", "PRODUCT_DESIGN");
    }

    @Test
    @DisplayName("REQ-12 数据为空时返回空列表，不伪造筛选项")
    void options_emptyDataReturnsEmptyLists() {
        when(filterOptionMapper.listRegions()).thenReturn(null);
        when(filterOptionMapper.listIndustries()).thenReturn(null);

        FilterOptionsVO options = service.options();

        assertThat(options.regions()).isEmpty();
        assertThat(options.industries()).isEmpty();
    }
}
