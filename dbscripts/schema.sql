create table usertable
(
    user_id       uuid         not null,
    username      varchar(255) not null
        constraint usertable_pkey
            primary key,
    password      varchar(255) not null,
    first_name    varchar(255),
    last_name     varchar(255),
    middle_name   varchar(255),
    suffix        varchar(255),
    date_of_birth varchar(255) not null,
    email         varchar(255) not null,
    phone         varchar(255) not null,
    line1         varchar(255),
    line2         varchar(255),
    city          varchar(255),
    state         varchar(255),
    postal_code   varchar(255)

);
