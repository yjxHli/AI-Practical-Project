package com.xjy.data.model;

import java.util.List;

/**
 * 通用分页载荷（records + total），与 plan §3.2 Page 形态对齐。
 */
public record PageVO<T>(List<T> records, long total) {
}
