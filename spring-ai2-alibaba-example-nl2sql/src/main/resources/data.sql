-- 示例数据：下单时间用「相对当前日期」生成，保证任何时间运行，
-- 「最近 30 天」这类问题都能查到数据，不依赖固定年份。

insert into users (id, username, email, city, created_at) values
    (1, '张三', 'zhangsan@example.com', '北京', dateadd('DAY', -120, current_timestamp)),
    (2, '李四', 'lisi@example.com', '上海', dateadd('DAY', -90, current_timestamp)),
    (3, '王五', 'wangwu@example.com', '广州', dateadd('DAY', -75, current_timestamp)),
    (4, '赵六', 'zhaoliu@example.com', '深圳', dateadd('DAY', -50, current_timestamp)),
    (5, '孙七', 'sunqi@example.com', '杭州', dateadd('DAY', -20, current_timestamp));

insert into categories (id, name) values
    (1, '数码'),
    (2, '家居'),
    (3, '食品'),
    (4, '服饰');

insert into products (id, name, category_id, price, stock, status, created_at) values
    (1, '无线蓝牙耳机', 1, 399.00, 120, 'ON_SALE', dateadd('DAY', -100, current_timestamp)),
    (2, '机械键盘', 1, 599.00, 80, 'ON_SALE', dateadd('DAY', -95, current_timestamp)),
    (3, '保温杯', 2, 129.00, 200, 'ON_SALE', dateadd('DAY', -80, current_timestamp)),
    (4, '落地灯', 2, 289.00, 60, 'ON_SALE', dateadd('DAY', -70, current_timestamp)),
    (5, '云南小粒咖啡', 3, 89.00, 500, 'ON_SALE', dateadd('DAY', -60, current_timestamp)),
    (6, '坚果礼盒', 3, 159.00, 300, 'ON_SALE', dateadd('DAY', -45, current_timestamp)),
    (7, '纯棉T恤', 4, 79.00, 400, 'OFF_SALE', dateadd('DAY', -30, current_timestamp)),
    (8, '运动鞋', 4, 459.00, 150, 'ON_SALE', dateadd('DAY', -25, current_timestamp));

insert into orders (id, order_no, user_id, status, total_amount, created_at) values
    (1, 'SO20250101001', 1, 'PAID', 399.00, dateadd('DAY', -1, current_timestamp)),
    (2, 'SO20250101002', 2, 'COMPLETED', 599.00, dateadd('DAY', -3, current_timestamp)),
    (3, 'SO20250101003', 3, 'SHIPPED', 218.00, dateadd('DAY', -5, current_timestamp)),
    (4, 'SO20250101004', 1, 'COMPLETED', 447.00, dateadd('DAY', -8, current_timestamp)),
    (5, 'SO20250101005', 4, 'CANCELLED', 459.00, dateadd('DAY', -12, current_timestamp)),
    (6, 'SO20250101006', 5, 'COMPLETED', 267.00, dateadd('DAY', -20, current_timestamp)),
    (7, 'SO20250101007', 2, 'COMPLETED', 1397.00, dateadd('DAY', -35, current_timestamp)),
    (8, 'SO20250101008', 3, 'COMPLETED', 748.00, dateadd('DAY', -60, current_timestamp));

insert into order_items (order_id, product_id, quantity, unit_price) values
    (1, 1, 1, 399.00),
    (2, 2, 1, 599.00),
    (3, 3, 1, 129.00),
    (3, 5, 1, 89.00),
    (4, 4, 1, 289.00),
    (4, 7, 2, 79.00),
    (5, 8, 1, 459.00),
    (6, 5, 3, 89.00),
    (7, 1, 2, 399.00),
    (7, 2, 1, 599.00),
    (8, 4, 1, 289.00),
    (8, 8, 1, 459.00);
