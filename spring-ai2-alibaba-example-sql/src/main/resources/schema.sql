-- 作者
create table Authors
(
    id        int          not null auto_increment,
    firstName varchar(255) not null,
    lastName  varchar(255) not null,
    primary key (id)
);

-- 出版社
create table Publishers
(
    id   int          not null auto_increment,
    name varchar(255) not null,
    primary key (id)
);

-- 书籍
create table Books
(
    id            int          not null auto_increment,
    isbn          varchar(255) not null,
    title         varchar(255) not null,
    author_ref    int          not null,
    publisher_ref int          not null,
    primary key (id),
    foreign key (author_ref) references Authors (id),
    foreign key (publisher_ref) references Publishers (id)
);
