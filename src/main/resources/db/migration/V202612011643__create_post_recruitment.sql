CREATE TABLE post_recruitment (
    id uuid PRIMARY KEY NOT NULL,
    author_id uuid NOT NULL,
    type varchar(32) NOT NULL,
    title varchar(40) NOT NULL,
    body varchar(2000) NOT NULL,
    capacity integer NOT NULL,
    current_count integer NOT NULL,
    share_price bigint NOT NULL,
    deadline timestamptz(6) NOT NULL,
    join_mode varchar(32) NOT NULL,
    status varchar(32) NOT NULL,
    closed_at timestamptz(6),
    created_at timestamptz(6) NOT NULL,
    updated_at timestamptz(6) NOT NULL,
    deleted_at timestamptz(6),
    product_name varchar(40),
    product_category varchar(32),
    store_name varchar(30),
    food_category varchar(32),
    place_type varchar(32) NOT NULL,
    place_name varchar(40) NOT NULL,
    latitude numeric(18,15) NOT NULL,
    longitude numeric(18,15) NOT NULL,
    blurred_latitude numeric(18,15) NOT NULL,
    blurred_longitude numeric(18,15) NOT NULL,
    CONSTRAINT ck_post_capacity CHECK (capacity BETWEEN 2 AND 10),
    CONSTRAINT ck_post_current_count CHECK (current_count BETWEEN 1 AND capacity),
    CONSTRAINT ck_post_share_price CHECK (share_price BETWEEN 1 AND 500000),
    CONSTRAINT ck_post_type CHECK (type IN ('GROUP_BUY', 'DELIVERY')),
    CONSTRAINT ck_post_join_mode CHECK (join_mode IN ('APPROVAL', 'INSTANT')),
    CONSTRAINT ck_post_status CHECK (status IN ('RECRUITING', 'FILLED', 'CLOSED', 'CANCELED')),
    CONSTRAINT ck_post_place_type CHECK (place_type IN ('PUBLIC', 'RESIDENCE')),
    CONSTRAINT ck_post_coordinates CHECK (latitude BETWEEN 33 AND 39 AND longitude BETWEEN 124 AND 132),
    CONSTRAINT ck_post_type_fields CHECK (
        (type = 'GROUP_BUY' AND product_name IS NOT NULL AND product_category IS NOT NULL
            AND store_name IS NULL AND food_category IS NULL)
        OR (type = 'DELIVERY' AND store_name IS NOT NULL AND food_category IS NOT NULL
            AND product_name IS NULL AND product_category IS NULL))
);
CREATE INDEX idx_post_recruitment_status_deadline ON post_recruitment (status, deadline);
CREATE INDEX idx_post_recruitment_blurred_coordinates ON post_recruitment (blurred_latitude, blurred_longitude);
CREATE INDEX idx_post_recruitment_author_created ON post_recruitment (author_id, created_at);
