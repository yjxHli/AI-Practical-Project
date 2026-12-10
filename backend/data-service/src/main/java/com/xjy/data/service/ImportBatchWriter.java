package com.xjy.data.service;

import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.ImportTempRecordEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 导入批次写入器：单批次本地事务（批内全有或全无），并推进任务已处理记录数。
 * 独立 Bean 以保证每批独立事务代理生效（系统级失败仅回滚当前批次，已提交批次保留）。
 * Implements: spec.md#NFR-09、AC-87；plan.md#2.5 事务边界（单批次本地事务）。
 */
@Service
public class ImportBatchWriter {

    private final ImportTaskMapper importTaskMapper;

    public ImportBatchWriter(ImportTaskMapper importTaskMapper) {
        this.importTaskMapper = importTaskMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void append(long taskId, List<ImportTempRecordEntity> records) {
        records.forEach(record -> record.setTaskId(taskId));
        importTaskMapper.insertTempRecords(records);
        importTaskMapper.incrementTotalRecords(taskId, records.size());
    }
}
