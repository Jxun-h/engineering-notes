create table stock_item (
    sku     varchar(32) primary key,
    on_hand int not null
);

create table fulfillment_order (
    order_id varchar(32) primary key,
    sku      varchar(32) not null,
    quantity int         not null,
    status   varchar(16) not null
);

-- request_id 의 PK 제약이 멱등 가드다.
-- 애플리케이션이 "있는지 보고 없으면 넣는" 것이 아니라, 넣어 보고 DB 가 거절하게 한다.
create table fulfillment_log (
    request_id varchar(64) primary key,
    order_id   varchar(32) not null,
    deducted   int         not null
);
