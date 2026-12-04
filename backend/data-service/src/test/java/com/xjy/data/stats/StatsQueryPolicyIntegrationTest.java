package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;

import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T152 统计 SQL 集成测试（真实 MySQL，plan §5.2 ③ 五组合矩阵）。
 * 说明：本机无 Docker，按 plan.md#5.2 “CI 受限则本地集成 profile” 以
 * STATS_IT_DB_URL 指向独立测试库执行；未设置时整类显式跳过（skip ≠ 通过）。
 * Implements: spec.md#INV-01、INV-02、INV-09、AC-20、AC-85；plan.md#2.4、#5.2 ③。
 */
@DisplayName("StatsMapper 统计口径（真实 MySQL）")
class StatsQueryPolicyIntegrationTest {

  private static final String URL = System.getenv("STATS_IT_DB_URL");
  private static final String USER = envOrDefault("STATS_IT_DB_USER", "root");
  private static final String PASSWORD = envOrDefault("STATS_IT_DB_PASSWORD", "");

  private static SqlSessionFactory sqlSessionFactory;

  @BeforeAll
  static void setUp() throws Exception {
    Assumptions.assumeTrue(URL != null && !URL.isBlank(),
        "需设置 STATS_IT_DB_URL 指向独立测试库后执行 MySQL 集成测试");
    seedDatabase();
    sqlSessionFactory = buildSqlSessionFactory();
  }

  @AfterAll
  static void tearDown() throws Exception {
    if (sqlSessionFactory == null) {
      return;
    }
    try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
        Statement statement = connection.createStatement()) {
      statement.execute("DROP TABLE IF EXISTS job_record");
    }
  }

  @Test
  @DisplayName("AC-20/AC-85 五组合矩阵：SQL 计数与 StatsQueryPolicy 一致（INV-01/02/09）")
  void countsFollowMatrix() {
    try (SqlSession session = sqlSessionFactory.openSession()) {
      StatsMapper mapper = session.getMapper(StatsMapper.class);

      assertThat(mapper.countJobs(new StatsCriteria(Scope.TOTAL, null, null, null, null, null)))
          .as("岗位需求总量：排除重复，含未打标/打标失败")
          .isEqualTo(4);
      assertThat(mapper.countJobs(new StatsCriteria(Scope.EFFECTIVE_JOB, null, null, null, null, null)))
          .as("有效职位：去重+岗位族+打标完成")
          .isEqualTo(1);
      assertThat(mapper.countJobs(new StatsCriteria(Scope.LABELED_JOB, null, null, null, null, null)))
          .as("技能标签口径：去重+打标完成，不要求岗位族")
          .isEqualTo(2);
      assertThat(mapper.countJobs(new StatsCriteria(Scope.AI_COLLAB, null, null, null, null, null)))
          .as("AI 协同占比：在有效职位基础上再限定协同标记")
          .isEqualTo(1);
    }
  }

  @Test
  @DisplayName("INV-06 时间归属过滤：按发布日期范围统计")
  void countsFollowPublishDateRange() {
    try (SqlSession session = sqlSessionFactory.openSession()) {
      StatsMapper mapper = session.getMapper(StatsMapper.class);

      assertThat(mapper.countJobs(new StatsCriteria(Scope.TOTAL,
              LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 2), null, null, null)))
          .isEqualTo(2);
    }
  }

  @Test
  @DisplayName("REQ-13 微趋势：按发布日期分组计数并映射为 DailyJobCount")
  void dailyCountsGroupByPublishDate() {
    try (SqlSession session = sqlSessionFactory.openSession()) {
      StatsMapper mapper = session.getMapper(StatsMapper.class);

      assertThat(mapper.countByPublishDate(new StatsCriteria(Scope.TOTAL,
              LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 3), null, null, null)))
          .extracting(row -> row.getDay() + "=" + row.getCount())
          .containsExactly("2026-07-01=1", "2026-07-02=1", "2026-07-03=1");
    }
  }

  @Test
  @DisplayName("AC-14 筛选维度入 SQL：区域/行业/岗位族组合联动统计与微趋势")
  void filtersApplyToCounts() {
    try (SqlSession session = sqlSessionFactory.openSession()) {
      StatsMapper mapper = session.getMapper(StatsMapper.class);

      assertThat(mapper.countJobs(new StatsCriteria(Scope.TOTAL, null, null, "江苏省", null, null)))
          .as("省级区域筛选（province）")
          .isEqualTo(2);
      assertThat(mapper.countJobs(new StatsCriteria(Scope.TOTAL, null, null, "南京市", null, null)))
          .as("市级区域筛选（work_city）")
          .isEqualTo(1);
      assertThat(mapper.countJobs(StatsCriteria.of(Scope.TOTAL, null, null,
              new DashboardFilter(PeriodType.YEAR, "2026", "长三角", null, null))))
          .as("长三角全域不生成区域过滤")
          .isEqualTo(4);
      assertThat(mapper.countJobs(new StatsCriteria(Scope.TOTAL, null, null, null, "互联网", null)))
          .as("行业筛选（industry_category）")
          .isEqualTo(2);
      assertThat(mapper.countJobs(new StatsCriteria(Scope.TOTAL, null, null, null, null, "SOFTWARE_RD")))
          .as("岗位族筛选（job_family）")
          .isEqualTo(2);
      assertThat(mapper.countJobs(new StatsCriteria(
              Scope.TOTAL, null, null, "江苏省", "互联网", "SOFTWARE_RD")))
          .as("三维组合筛选")
          .isEqualTo(1);
      assertThat(mapper.countByPublishDate(new StatsCriteria(
              Scope.TOTAL, LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 3), null, "互联网", null)))
          .as("微趋势同样按筛选维度过滤")
          .extracting(row -> row.getDay() + "=" + row.getCount())
          .containsExactly("2026-07-01=1", "2026-07-03=1");
    }
  }

  private static void seedDatabase() throws Exception {
    try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
        Statement statement = connection.createStatement()) {
      statement.execute("DROP TABLE IF EXISTS job_record");
      statement.execute("""
          CREATE TABLE job_record (
            id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
            publish_date DATE NULL,
            province VARCHAR(64) NULL,
            work_city VARCHAR(64) NULL,
            industry_category VARCHAR(128) NULL,
            job_family VARCHAR(16) NULL,
            duplicate_flag TINYINT(1) NOT NULL DEFAULT 0,
            discard_flag TINYINT(1) NOT NULL DEFAULT 0,
            labeling_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
            ai_collab_flag TINYINT(1) NOT NULL DEFAULT 0
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
          """);
      statement.execute("""
          INSERT INTO job_record
            (publish_date, province, work_city, industry_category, job_family,
             duplicate_flag, discard_flag, labeling_status, ai_collab_flag)
          VALUES
            ('2026-07-01', '江苏省', '南京市', '互联网', 'SOFTWARE_RD', 0, 0, 'COMPLETED', 1),
            ('2026-07-02', '江苏省', '苏州市', '制造业', NULL,          0, 0, 'COMPLETED', 0),
            ('2026-07-03', '浙江省', '杭州市', '互联网', 'SOFTWARE_RD', 0, 0, 'PENDING',   0),
            ('2026-07-04', '江苏省', '南京市', '互联网', 'SOFTWARE_RD', 1, 0, 'COMPLETED', 1),
            ('2026-07-05', '上海市', '上海市', '金融',   NULL,          0, 0, 'FAILED',    0)
          """);
    }
  }

  private static SqlSessionFactory buildSqlSessionFactory() throws Exception {
    UnpooledDataSource dataSource =
        new UnpooledDataSource("com.mysql.cj.jdbc.Driver", URL, USER, PASSWORD);
    Configuration configuration =
        new Configuration(new Environment("stats-it", new JdbcTransactionFactory(), dataSource));
    try (InputStream input = Resources.getResourceAsStream("mapper/StatsMapper.xml")) {
      new XMLMapperBuilder(input, configuration, "mapper/StatsMapper.xml", configuration.getSqlFragments())
          .parse();
    }
    return new SqlSessionFactoryBuilder().build(configuration);
  }

  private static String envOrDefault(String name, String fallback) {
    String value = System.getenv(name);
    return value == null || value.isBlank() ? fallback : value;
  }
}
