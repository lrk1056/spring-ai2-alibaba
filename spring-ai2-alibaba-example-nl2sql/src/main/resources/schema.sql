-- NL2SQL 示例库：一个精简的电商业务模型（用户、分类、商品、订单、订单明细）
-- H2 使用 MySQL 兼容模式，建表语句保持与 MySQL 接近；表名与字段注释通过 COMMENT ON 写入元数据

drop table if exists order_items;
drop table if exists orders;
drop table if exists products;
drop table if exists categories;
drop table if exists users;

create table users
(
    id         bigint       not null auto_increment,
    username   varchar(64)  not null,
    email      varchar(128) not null,
    city       varchar(64),
    created_at timestamp    not null default current_timestamp,
    primary key (id)
);

create table categories
(
    id   bigint      not null auto_increment,
    name varchar(64) not null,
    primary key (id)
);

create table products
(
    id          bigint         not null auto_increment,
    name        varchar(128)   not null,
    category_id bigint         not null,
    price       decimal(10, 2) not null,
    stock       int            not null default 0,
    status      varchar(32)    not null default 'ON_SALE',
    created_at  timestamp      not null default current_timestamp,
    primary key (id),
    constraint fk_products_category foreign key (category_id) references categories (id)
);

create table orders
(
    id           bigint         not null auto_increment,
    order_no     varchar(32)    not null,
    user_id      bigint         not null,
    status       varchar(32)    not null,
    total_amount decimal(12, 2) not null,
    created_at   timestamp      not null,
    primary key (id),
    constraint uk_orders_no unique (order_no),
    constraint fk_orders_user foreign key (user_id) references users (id)
);

create table order_items
(
    id         bigint         not null auto_increment,
    order_id   bigint         not null,
    product_id bigint         not null,
    quantity   int            not null,
    unit_price decimal(10, 2) not null,
    primary key (id),
    constraint fk_items_order foreign key (order_id) references orders (id),
    constraint fk_items_product foreign key (product_id) references products (id)
);

comment
on table users is '用户表';
comment
on column users.id is '用户ID';
comment
on column users.username is '用户名';
comment
on column users.email is '邮箱';
comment
on column users.city is '所在城市';
comment
on column users.created_at is '注册时间';

comment
on table categories is '商品分类表';
comment
on column categories.id is '分类ID';
comment
on column categories.name is '分类名称';

comment
on table products is '商品表';
comment
on column products.id is '商品ID';
comment
on column products.name is '商品名称';
comment
on column products.category_id is '所属分类ID';
comment
on column products.price is '销售单价';
comment
on column products.stock is '库存数量';
comment
on column products.status is '商品状态：ON_SALE 在售，OFF_SALE 下架';
comment
on column products.created_at is '上架时间';

comment
on table orders is '订单表';
comment
on column orders.id is '订单ID';
comment
on column orders.order_no is '订单编号';
comment
on column orders.user_id is '下单用户ID';
comment
on column orders.status is '订单状态：PAID 已支付，SHIPPED 已发货，COMPLETED 已完成，CANCELLED 已取消';
comment
on column orders.total_amount is '订单总金额';
comment
on column orders.created_at is '下单时间';

comment
on table order_items is '订单明细表';
comment
on column order_items.id is '明细ID';
comment
on column order_items.order_id is '订单ID';
comment
on column order_items.product_id is '商品ID';
comment
on column order_items.quantity is '购买数量';
comment
on column order_items.unit_price is '成交单价';
