-- 课程更新任务表：记录课程内容/技能点/实践项目的更新诉求与完成期限。
CREATE TABLE IF NOT EXISTS course_update_task (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  course_id BIGINT UNSIGNED NOT NULL,
  update_type VARCHAR(32) NOT NULL,
  due_date DATE DEFAULT NULL,
  description VARCHAR(500) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_cut_course (course_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
