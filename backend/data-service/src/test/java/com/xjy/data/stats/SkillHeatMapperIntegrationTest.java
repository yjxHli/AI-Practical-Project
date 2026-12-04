package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;

import com.xjy.data.mapper.SkillHeatMapper;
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
 * T158 技能标签热度 SQL 集成测试（真实 MySQL，AC-18 口径）。
 * 说明：与 StatsQueryPolicyIntegrationTest 一致，以 STATS_IT_DB_URL 指向独立测试库执行；
 * 未设置时整类显式跳过（skip ≠ 通过）。
 * Implements: spec.md#REQ-14、AC-18、INV-01、INV-09；plan.md#3.2、#5.2。
 */
@DisplayName("SkillHeatMapper 技能标签热度（真实 MySQL）")
class SkillHeatMapperIntegrationTest {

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
      statement.execute("DROP TABLE IF EXISTS job_tag");
      statement.execute("DROP TABLE IF EXISTS tag_mapping");
      statement.execute("DROP TABLE IF EXISTS std_skill_tag");
      statement.execute("DROP TABLE IF EXISTS stat_tag_first_seen");
    }
  }

  @Test
  @DisplayName("AC-18 季度：去重标签数、首次出现落在本期的新增数、按月去重数量")
  void quarterlyTagHeatFollowsFirstAppearance() {
    try (SqlSession session = sqlSessionFactory.openSession()) {
      SkillHeatMapper mapper = session.getMapper(SkillHeatMapper.class);
      StatsCriteria criteria = new StatsCriteria(
          Scope.LABELED_JOB, LocalDate.of(2026, 7, 1), LocalDate.of(2026, 9, 30),
          null, null, null);

      assertThat(mapper.countDistinctTags(criteria))
          .as("季度内去重标签数（排除重复与未打标）")
          .isEqualTo(4);
      assertThat(mapper.countNewTags(criteria))
          .as("新增=首次出现落在本期（Java 上年已出现，不计新增）")
          .isEqualTo(3);
      assertThat(mapper.countDistinctTagsByMonth(criteria))
          .as("按月去重标签数量（9 月无有效数据）")
          .extracting(row -> row.getMonth() + "=" + row.getCount())
          .containsExactly("7=3", "8=2");
    }
  }

  @Test
  @DisplayName("AC-14/AC-18 筛选维度联动：区域/岗位族过滤同样作用于标签统计")
  void filtersApplyToTagHeat() {
    try (SqlSession session = sqlSessionFactory.openSession()) {
      SkillHeatMapper mapper = session.getMapper(SkillHeatMapper.class);
      LocalDate start = LocalDate.of(2026, 7, 1);
      LocalDate end = LocalDate.of(2026, 9, 30);

      assertThat(mapper.countDistinctTags(new StatsCriteria(
              Scope.LABELED_JOB, start, end, "江苏省", null, null)))
          .as("区域筛选作用于标签统计")
          .isEqualTo(3);
      assertThat(mapper.countNewTags(new StatsCriteria(
              Scope.LABELED_JOB, start, end, "江苏省", null, null)))
          .as("区域筛选下新增数")
          .isEqualTo(2);
      assertThat(mapper.countDistinctTags(new StatsCriteria(
              Scope.LABELED_JOB, start, end, null, null, "SOFTWARE_RD")))
          .as("岗位族筛选作用于标签统计")
          .isEqualTo(3);
    }
  }

  private static void seedDatabase() throws Exception {
    try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
        Statement statement = connection.createStatement()) {
      statement.execute("DROP TABLE IF EXISTS job_record");
      statement.execute("DROP TABLE IF EXISTS job_tag");
      statement.execute("DROP TABLE IF EXISTS tag_mapping");
      statement.execute("DROP TABLE IF EXISTS std_skill_tag");
      statement.execute("DROP TABLE IF EXISTS stat_tag_first_seen");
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
            labeling_status VARCHAR(16) NOT NULL DEFAULT 'PENDING'
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
          """);
      statement.execute("""
          CREATE TABLE std_skill_tag (
            id BIGINT UNSIGNED PRIMARY KEY,
            tag_name VARCHAR(128) NOT NULL
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
          """);
      statement.execute("""
          CREATE TABLE job_tag (
            id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
            job_id BIGINT UNSIGNED NOT NULL,
            tag_name VARCHAR(128) NOT NULL
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
          """);
      statement.execute("""
          CREATE TABLE tag_mapping (
            id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,
            job_tag_id BIGINT UNSIGNED NOT NULL,
            std_tag_id BIGINT UNSIGNED NOT NULL,
            map_status VARCHAR(16) NOT NULL
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
          """);

      statement.execute("""
          INSERT INTO std_skill_tag (id, tag_name) VALUES
            (1, 'Java'), (2, 'Python'), (3, 'SQL'), (4, 'Docker')
          """);
      statement.execute("""
          INSERT INTO job_record
            (id, publish_date, province, work_city, industry_category, job_family,
             duplicate_flag, discard_flag, labeling_status)
          VALUES
            (1, '2026-07-01', '江苏省', '南京市', '互联网', 'SOFTWARE_RD', 0, 0, 'COMPLETED'),
            (2, '2026-07-02', '江苏省', '苏州市', '制造业', NULL,          0, 0, 'COMPLETED'),
            (3, '2026-08-05', '浙江省', '杭州市', '互联网', 'SOFTWARE_RD', 0, 0, 'COMPLETED'),
            (4, '2026-09-10', '江苏省', '南京市', '互联网', 'SOFTWARE_RD', 0, 0, 'PENDING'),
            (5, '2026-09-15', '江苏省', '南京市', '互联网', 'SOFTWARE_RD', 1, 0, 'COMPLETED'),
            (6, '2025-12-01', '江苏省', '南京市', '互联网', 'SOFTWARE_RD', 0, 0, 'COMPLETED')
          """);
      statement.execute("""
          INSERT INTO job_tag (id, job_id, tag_name) VALUES
            (1, 1, 'Java'), (2, 1, 'Python'), (3, 2, 'SQL'),
            (4, 3, 'Java'), (5, 3, 'Docker'), (6, 4, 'SQL'),
            (7, 5, 'Python'), (8, 6, 'Java')
          """);
      statement.execute("""
          INSERT INTO tag_mapping (job_tag_id, std_tag_id, map_status) VALUES
            (1, 1, 'MAPPED'), (2, 2, 'MAPPED'), (3, 3, 'MAPPED'),
            (4, 1, 'MAPPED'), (5, 4, 'MAPPED'), (6, 3, 'MAPPED'),
            (7, 2, 'MAPPED'), (8, 1, 'MAPPED')
          """);
      statement.execute("""
          CREATE TABLE stat_tag_first_seen (
            std_tag_id BIGINT UNSIGNED NOT NULL,
            province VARCHAR(64) NOT NULL,
            work_city VARCHAR(64) NOT NULL,
            industry_category VARCHAR(128) NOT NULL DEFAULT '',
            job_family VARCHAR(16) NOT NULL DEFAULT '',
            first_publish_date DATE NOT NULL,
            PRIMARY KEY (std_tag_id, province, work_city, industry_category, job_family)
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
          """);
      statement.execute("""
          INSERT INTO stat_tag_first_seen
            (std_tag_id, province, work_city, industry_category, job_family, first_publish_date)
          SELECT st.id, jr.province, jr.work_city,
                 COALESCE(jr.industry_category, ''), COALESCE(jr.job_family, ''),
                 MIN(jr.publish_date)
          FROM job_record jr
          JOIN job_tag jt ON jt.job_id = jr.id
          JOIN tag_mapping tm ON tm.job_tag_id = jt.id AND tm.map_status = 'MAPPED'
          JOIN std_skill_tag st ON st.id = tm.std_tag_id
          WHERE jr.discard_flag = 0 AND jr.duplicate_flag = 0
            AND jr.labeling_status = 'COMPLETED'
          GROUP BY st.id, jr.province, jr.work_city,
                   COALESCE(jr.industry_category, ''), COALESCE(jr.job_family, '')
          """);
    }
  }

  private static SqlSessionFactory buildSqlSessionFactory() throws Exception {
    UnpooledDataSource dataSource =
        new UnpooledDataSource("com.mysql.cj.jdbc.Driver", URL, USER, PASSWORD);
    Configuration configuration =
        new Configuration(new Environment("skill-heat-it", new JdbcTransactionFactory(), dataSource));
    try (InputStream input = Resources.getResourceAsStream("mapper/SkillHeatMapper.xml")) {
      new XMLMapperBuilder(input, configuration, "mapper/SkillHeatMapper.xml",
          configuration.getSqlFragments()).parse();
    }
    return new SqlSessionFactoryBuilder().build(configuration);
  }

  private static String envOrDefault(String name, String fallback) {
    String value = System.getenv(name);
    return value == null || value.isBlank() ? fallback : value;
  }
}
