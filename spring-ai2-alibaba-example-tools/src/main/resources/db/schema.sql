-- 课程7 示例表：订单表。spring.sql.init.mode=always 时每次启动都会执行本脚本。
CREATE TABLE IF NOT EXISTS t_order
(
    id            BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no      VARCHAR(64) NOT NULL COMMENT '订单号',
    customer_name VARCHAR(100) NOT NULL COMMENT '客户名称',
    amount        DECIMAL(12, 2) NOT NULL COMMENT '订单金额',
    create_time   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订单表';

-- 示例订单：order_no 上有唯一索引，重复启动用 INSERT IGNORE 避免主键/订单号冲突。
INSERT IGNORE INTO t_order (order_no, customer_name, amount, create_time)
VALUES ('SO001', '张三', 199.00, '2026-12-01 10:00:00');

INSERT IGNORE INTO t_order (order_no, customer_name, amount, create_time)
VALUES ('SO002', '李四', 299.00, '2026-12-02 11:30:00');

INSERT IGNORE INTO t_order (order_no, customer_name, amount, create_time)
VALUES ('SO003', '王五', 399.00, '2026-12-03 15:45:00');
