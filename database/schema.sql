-- MySQL 8.0.16+ / InnoDB. Run only in an empty schema. No DROP or automatic reset.
SET NAMES utf8mb4;

-- 虚构学籍
CREATE TABLE campus_student (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    student_no VARCHAR(32) NOT NULL,
    real_name VARCHAR(64) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uq_student_no (student_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 账号
CREATE TABLE account (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    avatar_key VARCHAR(255) NULL,
    role VARCHAR(32) NOT NULL DEFAULT 'USER',
    student_id BIGINT NULL,
    verified_at DATETIME(3) NULL,
    nickname VARCHAR(40) NOT NULL,
    bio VARCHAR(300) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uq_username (username),
    UNIQUE KEY uq_student_id (student_id),
    FOREIGN KEY (student_id) REFERENCES campus_student(id),
    CHECK (role IN ('USER','ADMIN')),
    CHECK ((student_id IS NULL) = (verified_at IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 商品分类
CREATE TABLE category (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(40) NOT NULL,
    sort_no INT NOT NULL DEFAULT 0,
    enabled TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uq_name (name),
    CHECK (enabled IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 商品
CREATE TABLE product (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    seller_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    view_count BIGINT NOT NULL DEFAULT 0,
    title VARCHAR(120) NOT NULL,
    description TEXT NOT NULL,
    fault_text TEXT NULL,
    price DECIMAL(10,2) NOT NULL,
    condition_code VARCHAR(32) NOT NULL,
    trade_status VARCHAR(32) NOT NULL DEFAULT 'FREE',
    audit_status VARCHAR(32) NOT NULL DEFAULT 'NORMAL',
    pause_reason VARCHAR(32) NOT NULL DEFAULT 'NONE',
    area VARCHAR(100) NOT NULL,
    edition VARCHAR(80) NULL,
    model VARCHAR(80) NULL,
    published_at DATETIME(3) NOT NULL,
    version INT NOT NULL DEFAULT 1,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_seller_id_created_at (seller_id,created_at),
    FOREIGN KEY (seller_id) REFERENCES account(id),
    FOREIGN KEY (category_id) REFERENCES category(id),
    CHECK (price >= 0 AND version > 0 AND view_count >= 0),
    CHECK (trade_status IN ('FREE','RESERVED','SOLD')),
    CHECK (audit_status IN ('NORMAL','BLOCKED','PENDING')),
    CHECK (pause_reason IN ('NONE','SELLER','RULING'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 商品图片
CREATE TABLE product_image (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    file_key VARCHAR(255) NOT NULL,
    sort_no INT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uq_product_id_sort_no (product_id,sort_no),
    FOREIGN KEY (product_id) REFERENCES product(id),
    CHECK (sort_no >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 面交时段
CREATE TABLE meetup_slot (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    start_at DATETIME(3) NOT NULL,
    end_at DATETIME(3) NOT NULL,
    removed_at DATETIME(3) NULL,
    place VARCHAR(160) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_product_id_removed_at_start_at (product_id,removed_at,start_at),
    UNIQUE KEY uq_product_id_id (product_id,id),
    FOREIGN KEY (product_id) REFERENCES product(id),
    CHECK (end_at > start_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 商品审核
CREATE TABLE product_audit (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    admin_id BIGINT NULL,
    product_version INT NOT NULL,
    action VARCHAR(32) NOT NULL,
    result VARCHAR(32) NULL,
    reason TEXT NULL,
    decided_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_product_id_created_at (product_id,created_at),
    KEY ix_result_action_created_at (result,action,created_at),
    FOREIGN KEY (product_id) REFERENCES product(id),
    FOREIGN KEY (admin_id) REFERENCES account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 浏览历史
CREATE TABLE browse_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    viewed_at DATETIME(3) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_user_id_viewed_at_product_id (user_id,viewed_at,product_id),
    KEY ix_viewed_at_product_id_user_id (viewed_at,product_id,user_id),
    FOREIGN KEY (user_id) REFERENCES account(id),
    FOREIGN KEY (product_id) REFERENCES product(id),
    FOREIGN KEY (category_id) REFERENCES category(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 收藏区间
CREATE TABLE favorite (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    added_at DATETIME(3) NOT NULL,
    removed_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    active_product_id BIGINT GENERATED ALWAYS AS
        (IF(removed_at IS NULL, product_id, NULL)) STORED,
    UNIQUE KEY uq_user_id_active_product_id (user_id,active_product_id),
    KEY ix_user_id_added_at (user_id,added_at),
    KEY ix_added_at_removed_at_product_id (added_at,removed_at,product_id),
    FOREIGN KEY (user_id) REFERENCES account(id),
    FOREIGN KEY (product_id) REFERENCES product(id),
    FOREIGN KEY (category_id) REFERENCES category(id),
    CHECK (removed_at IS NULL OR removed_at >= added_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 商品曝光
CREATE TABLE product_exposure (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NULL,
    product_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    channel VARCHAR(32) NOT NULL,
    position INT NOT NULL,
    shown_at DATETIME(3) NOT NULL,
    batch_no VARCHAR(64) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uq_batch_no_position (batch_no,position),
    KEY ix_user_id_shown_at (user_id,shown_at),
    FOREIGN KEY (user_id) REFERENCES account(id),
    FOREIGN KEY (product_id) REFERENCES product(id),
    FOREIGN KEY (category_id) REFERENCES category(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 交易订单
CREATE TABLE trade_order (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    slot_id BIGINT NOT NULL,
    buyer_id BIGINT NOT NULL,
    seller_id BIGINT NOT NULL,
    request_no VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'WAITING',
    cancel_source VARCHAR(32) NULL,
    completion_type VARCHAR(32) NULL,
    agreed_price DECIMAL(10,2) NOT NULL,
    snapshot JSON NOT NULL,
    start_at DATETIME(3) NOT NULL,
    end_at DATETIME(3) NOT NULL,
    buyer_confirmed_at DATETIME(3) NULL,
    seller_confirmed_at DATETIME(3) NULL,
    due_at DATETIME(3) NULL,
    cancelled_at DATETIME(3) NULL,
    completed_at DATETIME(3) NULL,
    cancel_reason TEXT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    active_product_id BIGINT GENERATED ALWAYS AS
        (IF(status IN ('WAITING','ONE_CONFIRMED','DISPUTED'), product_id, NULL)) STORED,
    UNIQUE KEY uq_buyer_id_request_no (buyer_id,request_no),
    UNIQUE KEY uq_active_product_id (active_product_id),
    KEY ix_buyer_id_created_at (buyer_id,created_at),
    KEY ix_seller_id_created_at (seller_id,created_at),
    KEY ix_product_id_created_at (product_id,created_at),
    KEY ix_status_due_at (status,due_at),
    KEY ix_status_completed_at (status,completed_at),
    KEY ix_status_cancelled_at (status,cancelled_at),
    FOREIGN KEY (product_id) REFERENCES product(id),
    FOREIGN KEY (buyer_id) REFERENCES account(id),
    FOREIGN KEY (seller_id) REFERENCES account(id),
    FOREIGN KEY (product_id,slot_id) REFERENCES meetup_slot(product_id,id),
    CHECK (buyer_id <> seller_id),
    CHECK (agreed_price >= 0 AND end_at > start_at),
    CHECK (status IN ('WAITING','ONE_CONFIRMED','DISPUTED','COMPLETED','CANCELLED')),
    CHECK ((status IN ('WAITING','ONE_CONFIRMED')) = (due_at IS NOT NULL)),
    CHECK ((status='COMPLETED') = (completed_at IS NOT NULL)),
    CHECK ((status='CANCELLED') = (cancelled_at IS NOT NULL)),
    CHECK (status <> 'WAITING' OR (buyer_confirmed_at IS NULL AND seller_confirmed_at IS NULL)),
    CHECK (status NOT IN ('ONE_CONFIRMED','DISPUTED') OR ((buyer_confirmed_at IS NULL) <> (seller_confirmed_at IS NULL))),
    CHECK (status <> 'CANCELLED' OR (cancel_source IS NOT NULL AND cancel_reason IS NOT NULL AND CHAR_LENGTH(TRIM(cancel_reason)) > 0)),
    CHECK (status <> 'COMPLETED' OR (completion_type IS NOT NULL AND (completion_type='RULING' OR (completion_type='BOTH' AND buyer_confirmed_at IS NOT NULL AND seller_confirmed_at IS NOT NULL))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 订单留言
CREATE TABLE order_message (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    sender_id BIGINT NOT NULL,
    body VARCHAR(2000) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_order_id_created_at_id (order_id,created_at,id),
    FOREIGN KEY (order_id) REFERENCES trade_order(id),
    FOREIGN KEY (sender_id) REFERENCES account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 模拟结算
CREATE TABLE settlement (
    order_id BIGINT NOT NULL PRIMARY KEY,
    amount DECIMAL(10,2) NOT NULL,
    settled_at DATETIME(3) NOT NULL,
    source VARCHAR(32) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    FOREIGN KEY (order_id) REFERENCES trade_order(id),
    CHECK (amount >= 0 AND source IN ('BOTH','RULING'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 交易争议
CREATE TABLE dispute (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    applicant_id BIGINT NULL,
    handler_id BIGINT NULL,
    trigger_type VARCHAR(32) NOT NULL,
    result VARCHAR(32) NULL,
    reason TEXT NOT NULL,
    decision_reason TEXT NULL,
    decided_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uq_order_id (order_id),
    KEY ix_decided_at_created_at (decided_at,created_at),
    FOREIGN KEY (order_id) REFERENCES trade_order(id),
    FOREIGN KEY (applicant_id) REFERENCES account(id),
    FOREIGN KEY (handler_id) REFERENCES account(id),
    CHECK (trigger_type IN ('MANUAL','TIMEOUT','TAKEDOWN')),
    CHECK ((trigger_type='MANUAL') = (applicant_id IS NOT NULL)),
    CHECK ((result IS NULL AND decided_at IS NULL AND decision_reason IS NULL) OR (result IS NOT NULL AND result IN ('COMPLETE','CANCEL') AND decided_at IS NOT NULL AND handler_id IS NOT NULL AND decision_reason IS NOT NULL AND CHAR_LENGTH(TRIM(decision_reason))>0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 争议举证
CREATE TABLE dispute_evidence (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    dispute_id BIGINT NOT NULL,
    author_id BIGINT NOT NULL,
    body TEXT NULL,
    image_keys JSON NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_dispute_id_created_at (dispute_id,created_at),
    FOREIGN KEY (dispute_id) REFERENCES dispute(id),
    FOREIGN KEY (author_id) REFERENCES account(id),
    CHECK (COALESCE(CHAR_LENGTH(TRIM(body)),0)>0 OR (image_keys IS NOT NULL AND JSON_TYPE(image_keys)='ARRAY' AND JSON_LENGTH(image_keys)>0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 操作日志
CREATE TABLE operation_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_id BIGINT NULL,
    target_id BIGINT NOT NULL,
    order_id BIGINT NULL,
    actor_type VARCHAR(32) NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    action VARCHAR(32) NOT NULL,
    from_state VARCHAR(32) NULL,
    to_state VARCHAR(32) NULL,
    request_no VARCHAR(64) NULL,
    reason TEXT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_order_id_created_at_id (order_id,created_at,id),
    KEY ix_target_type_target_id_created_at (target_type,target_id,created_at),
    FOREIGN KEY (actor_id) REFERENCES account(id),
    FOREIGN KEY (order_id) REFERENCES trade_order(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 交易评价
CREATE TABLE review (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    author_id BIGINT NOT NULL,
    recipient_id BIGINT NOT NULL,
    recipient_role VARCHAR(32) NOT NULL,
    stars TINYINT NOT NULL,
    text_hidden TINYINT NOT NULL DEFAULT 0,
    tags JSON NULL,
    body TEXT NULL,
    published_at DATETIME(3) NULL,
    invalidated_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uq_order_id_author_id (order_id,author_id),
    KEY ix_recipient_id_published_at_recipient_role (recipient_id,published_at,recipient_role),
    KEY ix_published_at_order_id (published_at,order_id),
    FOREIGN KEY (order_id) REFERENCES trade_order(id),
    FOREIGN KEY (author_id) REFERENCES account(id),
    FOREIGN KEY (recipient_id) REFERENCES account(id),
    CHECK (author_id <> recipient_id AND stars BETWEEN 1 AND 5),
    CHECK (recipient_role IN ('BUYER','SELLER') AND text_hidden IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 举报
CREATE TABLE report (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    reporter_id BIGINT NOT NULL,
    product_id BIGINT NULL,
    review_id BIGINT NULL,
    order_id BIGINT NULL,
    reported_user_id BIGINT NULL,
    handler_id BIGINT NULL,
    type VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    result VARCHAR(32) NULL,
    description TEXT NOT NULL,
    reason TEXT NULL,
    handled_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_status_created_at (status,created_at),
    KEY ix_reporter_id_created_at (reporter_id,created_at),
    FOREIGN KEY (reporter_id) REFERENCES account(id),
    FOREIGN KEY (product_id) REFERENCES product(id),
    FOREIGN KEY (review_id) REFERENCES review(id),
    FOREIGN KEY (order_id) REFERENCES trade_order(id),
    FOREIGN KEY (reported_user_id) REFERENCES account(id),
    FOREIGN KEY (handler_id) REFERENCES account(id),
    CHECK (status IN ('PENDING','RESOLVED')),
    CHECK (product_id IS NOT NULL OR review_id IS NOT NULL OR reported_user_id IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 举报凭证
CREATE TABLE report_evidence (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    report_id BIGINT NOT NULL,
    message_id BIGINT NULL,
    file_key VARCHAR(255) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uq_report_id_message_id (report_id,message_id),
    FOREIGN KEY (report_id) REFERENCES report(id),
    FOREIGN KEY (message_id) REFERENCES order_message(id),
    CHECK ((message_id IS NULL) <> (file_key IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 处罚
CREATE TABLE penalty (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    report_id BIGINT NULL,
    admin_id BIGINT NOT NULL,
    reason TEXT NOT NULL,
    original_type VARCHAR(32) NOT NULL,
    current_type VARCHAR(32) NOT NULL,
    original_days TINYINT NULL,
    starts_at DATETIME(3) NOT NULL,
    ends_at DATETIME(3) NULL,
    revoked_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_user_id_starts_at_ends_at (user_id,starts_at,ends_at),
    FOREIGN KEY (user_id) REFERENCES account(id),
    FOREIGN KEY (report_id) REFERENCES report(id),
    FOREIGN KEY (admin_id) REFERENCES account(id),
    CHECK (original_type IN ('WARNING','TEMP','PERMANENT') AND current_type IN ('WARNING','TEMP','PERMANENT')),
    CHECK ((original_type='TEMP' AND original_days IS NOT NULL AND original_days IN (3,7,30)) OR (original_type<>'TEMP' AND original_days IS NULL)),
    CHECK ((current_type='TEMP' AND ends_at IS NOT NULL AND ends_at>starts_at) OR (current_type<>'TEMP' AND ends_at IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 处罚申诉
CREATE TABLE appeal (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    penalty_id BIGINT NOT NULL,
    admin_id BIGINT NULL,
    reason TEXT NOT NULL,
    opinion TEXT NULL,
    image_keys JSON NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    decision VARCHAR(32) NULL,
    decided_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uq_penalty_id (penalty_id),
    KEY ix_status_created_at (status,created_at),
    FOREIGN KEY (penalty_id) REFERENCES penalty(id),
    FOREIGN KEY (admin_id) REFERENCES account(id),
    CHECK (status IN ('PENDING','RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 站内通知
CREATE TABLE notification (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    recipient_id BIGINT NOT NULL,
    target_id BIGINT NULL,
    category VARCHAR(32) NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    event_key VARCHAR(128) NOT NULL,
    title VARCHAR(100) NOT NULL,
    body VARCHAR(500) NOT NULL,
    read_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uq_recipient_id_event_key (recipient_id,event_key),
    KEY ix_recipient_id_read_at (recipient_id,read_at),
    KEY ix_recipient_id_category_created_at (recipient_id,category,created_at),
    FOREIGN KEY (recipient_id) REFERENCES account(id),
    CHECK (category IN ('TRADE','INTERACTION','AUDIT','SYSTEM'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
