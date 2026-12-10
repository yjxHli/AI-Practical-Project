-- 回填历史报告的评审进度（spec v2.66.0 / db-design v1.22.6）
-- 仅处理 review_progress_json 为空的报告；已有进度的报告不覆盖。
-- 第一阶段“院内初审”置为进行中；专家人数/查看状态按已有专家意见回填。
UPDATE report
SET review_progress_json = JSON_OBJECT(
    'expertCount', CASE
        WHEN review_opinions_json IS NULL THEN NULL
        ELSE JSON_LENGTH(review_opinions_json)
    END,
    'opinionDeadline', NULL,
    'viewed', CASE
        WHEN review_opinions_json IS NULL THEN FALSE
        ELSE TRUE
    END,
    'stages', JSON_ARRAY(
        JSON_OBJECT('reportReviewStage', '院内初审', 'reviewStatus', '进行中',
                    'reviewTime', NULL, 'reviewer', NULL, 'opinion', NULL),
        JSON_OBJECT('reportReviewStage', '校领导审阅', 'reviewStatus', '待评审',
                    'reviewTime', NULL, 'reviewer', NULL, 'opinion', NULL),
        JSON_OBJECT('reportReviewStage', '外部专家评审', 'reviewStatus', '待评审',
                    'reviewTime', NULL, 'reviewer', NULL, 'opinion', NULL),
        JSON_OBJECT('reportReviewStage', '成果发布与归档', 'reviewStatus', '待评审',
                    'reviewTime', NULL, 'reviewer', NULL, 'opinion', NULL)
    )
)
WHERE review_progress_json IS NULL;
