package com.xjy.data.mapper;

import com.xjy.data.model.CollectExecutionVO;
import com.xjy.data.model.CollectTask;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 采集任务配置与执行记录持久化（TABLE-41 collect_task；执行记录并入 TABLE-12 import_task）。
 * Implements: spec.md#REQ-75、AC-93；db-design.md#TABLE-41、TABLE-12、INDEX-38。
 */
@Mapper
public interface CollectTaskMapper {

    String COLUMNS = "id, task_name AS taskName, source_channel AS sourceChannel,"
            + " source_type AS sourceType, target_url AS targetUrl, frequency, incremental, enabled,"
            + " created_by AS createdBy, created_at AS createdAt, updated_at AS updatedAt";

    @Select("SELECT " + COLUMNS + " FROM collect_task ORDER BY id DESC")
    List<CollectTask> findAll();

    @Select("SELECT " + COLUMNS + " FROM collect_task WHERE id = #{id}")
    CollectTask findById(@Param("id") long id);

    @Insert("INSERT INTO collect_task (task_name, source_channel, source_type, target_url,"
            + " frequency, incremental, enabled, created_by)"
            + " VALUES (#{taskName}, #{sourceChannel}, #{sourceType}, #{targetUrl},"
            + " #{frequency}, #{incremental}, #{enabled}, #{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(CollectTask task);

    @Update("UPDATE collect_task SET task_name = #{taskName}, source_channel = #{sourceChannel},"
            + " source_type = #{sourceType}, target_url = #{targetUrl}, frequency = #{frequency},"
            + " incremental = #{incremental}, enabled = #{enabled}, updated_at = CURRENT_TIMESTAMP"
            + " WHERE id = #{id}")
    int update(CollectTask task);

    @Delete("DELETE FROM collect_task WHERE id = #{id}")
    int deleteById(@Param("id") long id);

    /** 启用中的采集任务数（enabled=1）。Implements: spec.md#REQ-75、AC-93。 */
    @Select("SELECT COUNT(*) FROM collect_task WHERE enabled = 1")
    long countEnabled();

    /**
     * 今日采集执行记录数：执行记录并入 import_task（collect_task_id 非空），
     * 统计创建时间在当天 00:00 起的执行任务。Implements: spec.md#REQ-75、AC-93；db-design.md#INDEX-38。
     */
    @Select("SELECT COUNT(*) FROM import_task WHERE collect_task_id IS NOT NULL"
            + " AND created_at >= #{startOfDay}")
    long countExecutionsSince(@Param("startOfDay") LocalDateTime startOfDay);

    /** 执行记录（采集执行并入 import_task），按执行时间倒序。 */
    @Select("SELECT task_code, collect_status, fetched_bytes, total_records, error_message, created_at"
            + " FROM import_task WHERE collect_task_id = #{collectTaskId} ORDER BY created_at DESC")
    @ConstructorArgs({
            @Arg(column = "task_code", javaType = String.class),
            @Arg(column = "collect_status", javaType = String.class),
            @Arg(column = "fetched_bytes", javaType = Long.class),
            @Arg(column = "total_records", javaType = Integer.class),
            @Arg(column = "error_message", javaType = String.class),
            @Arg(column = "created_at", javaType = LocalDateTime.class)
    })
    List<CollectExecutionVO> findExecutions(@Param("collectTaskId") long collectTaskId);
}
