CREATE TABLE gb_group_buy (
    id uuid PRIMARY KEY,
    type varchar NOT NULL CHECK (type IN ('GROUP_BUY', 'DELIVERY', 'SUBSCRIPTION')),
    host_member_id uuid NOT NULL,
    post_id uuid UNIQUE,
    status varchar NOT NULL CHECK (status IN ('ACTIVE', 'DISSOLVED')),
    created_at timestamptz NOT NULL,
    version bigint NOT NULL,
    CHECK ((type IN ('GROUP_BUY', 'DELIVERY') AND post_id IS NOT NULL)
        OR (type = 'SUBSCRIPTION' AND post_id IS NULL))
);

CREATE TABLE gb_participation (
    id uuid PRIMARY KEY,
    group_id uuid NOT NULL REFERENCES gb_group_buy(id),
    member_id uuid NOT NULL,
    joined_post_id uuid,
    role varchar NOT NULL CHECK (role IN ('HOST', 'MEMBER')),
    status varchar NOT NULL CHECK (status IN ('PENDING_APPROVAL', 'SCHEDULED', 'ACTIVE', 'ENDED')),
    payment_state varchar NOT NULL CHECK (payment_state IN ('NOT_REQUIRED', 'UNPAID', 'REQUESTED', 'PAID')),
    end_reason varchar CHECK (end_reason IN (
        'REJECTED', 'APPLICATION_CANCELED', 'CONDITIONS_CHANGED', 'POST_CLOSED', 'POST_CANCELED',
        'UNPAID', 'PAYMENT_FAILED_SYSTEM', 'LEFT', 'EXPELLED', 'MEMBER_WITHDRAWN',
        'MEMBER_SANCTIONED', 'DISSOLVED', 'AUTO_EXCLUDED'
    )),
    created_at timestamptz NOT NULL,
    version bigint NOT NULL,
    UNIQUE (id, group_id, member_id),
    CHECK ((role = 'HOST' AND payment_state = 'NOT_REQUIRED')
        OR (role = 'MEMBER' AND payment_state <> 'NOT_REQUIRED')),
    CHECK ((status = 'ENDED') = (end_reason IS NOT NULL))
);

CREATE UNIQUE INDEX gb_participation_ongoing_member_unique
    ON gb_participation (group_id, member_id) WHERE status <> 'ENDED';
CREATE UNIQUE INDEX gb_participation_host_unique
    ON gb_participation (group_id) WHERE role = 'HOST';

CREATE TABLE gb_participation_event (
    id uuid PRIMARY KEY,
    participation_id uuid NOT NULL,
    group_id uuid NOT NULL REFERENCES gb_group_buy(id),
    member_id uuid NOT NULL,
    event_type varchar NOT NULL,
    from_status varchar CHECK (from_status IN ('PENDING_APPROVAL', 'SCHEDULED', 'ACTIVE', 'ENDED')),
    to_status varchar NOT NULL CHECK (to_status IN ('PENDING_APPROVAL', 'SCHEDULED', 'ACTIVE', 'ENDED')),
    from_payment_state varchar CHECK (from_payment_state IN ('NOT_REQUIRED', 'UNPAID', 'REQUESTED', 'PAID')),
    to_payment_state varchar NOT NULL CHECK (to_payment_state IN ('NOT_REQUIRED', 'UNPAID', 'REQUESTED', 'PAID')),
    occurred_at timestamptz NOT NULL,
    recorded_at timestamptz NOT NULL,
    actor_type varchar NOT NULL CHECK (actor_type IN ('SELF', 'HOST', 'OPERATOR', 'SYSTEM', 'DOMAIN_EVENT')),
    actor_id uuid,
    post_id uuid,
    disposition_id uuid UNIQUE,
    report_ids uuid[] NOT NULL DEFAULT '{}',
    payment_id uuid,
    cause_event_id uuid UNIQUE,
    reason_code varchar,
    reason_detail text,
    FOREIGN KEY (participation_id, group_id, member_id)
        REFERENCES gb_participation (id, group_id, member_id)
);

CREATE INDEX gb_participation_event_participation_recorded_idx
    ON gb_participation_event (participation_id, recorded_at);
CREATE INDEX gb_participation_event_group_recorded_idx
    ON gb_participation_event (group_id, recorded_at);

CREATE FUNCTION gb_reject_history_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% does not allow %', TG_TABLE_NAME, TG_OP;
END;
$$;

CREATE TRIGGER gb_participation_event_no_update_delete
    BEFORE UPDATE OR DELETE ON gb_participation_event
    FOR EACH ROW EXECUTE FUNCTION gb_reject_history_mutation();
CREATE TRIGGER gb_participation_event_no_truncate
    BEFORE TRUNCATE ON gb_participation_event
    FOR EACH STATEMENT EXECUTE FUNCTION gb_reject_history_mutation();
CREATE TRIGGER gb_participation_no_delete
    BEFORE DELETE ON gb_participation
    FOR EACH ROW EXECUTE FUNCTION gb_reject_history_mutation();
CREATE TRIGGER gb_participation_no_truncate
    BEFORE TRUNCATE ON gb_participation
    FOR EACH STATEMENT EXECUTE FUNCTION gb_reject_history_mutation();
CREATE TRIGGER gb_group_buy_no_delete
    BEFORE DELETE ON gb_group_buy
    FOR EACH ROW EXECUTE FUNCTION gb_reject_history_mutation();
CREATE TRIGGER gb_group_buy_no_truncate
    BEFORE TRUNCATE ON gb_group_buy
    FOR EACH STATEMENT EXECUTE FUNCTION gb_reject_history_mutation();

CREATE FUNCTION gb_participation_guard_update() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.status = 'ENDED' THEN
        RAISE EXCEPTION 'gb_participation does not allow updates after ENDED';
    END IF;
    IF NEW.id IS DISTINCT FROM OLD.id
        OR NEW.group_id IS DISTINCT FROM OLD.group_id
        OR NEW.member_id IS DISTINCT FROM OLD.member_id
        OR NEW.joined_post_id IS DISTINCT FROM OLD.joined_post_id
        OR NEW.role IS DISTINCT FROM OLD.role
        OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
        RAISE EXCEPTION 'gb_participation does not allow changes to immutable fields';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER gb_participation_guard_update
    BEFORE UPDATE ON gb_participation
    FOR EACH ROW EXECUTE FUNCTION gb_participation_guard_update();

CREATE FUNCTION gb_group_buy_guard_update() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.status = 'DISSOLVED' THEN
        RAISE EXCEPTION 'gb_group_buy does not allow updates after DISSOLVED';
    END IF;
    IF NEW.id IS DISTINCT FROM OLD.id
        OR NEW.type IS DISTINCT FROM OLD.type
        OR NEW.host_member_id IS DISTINCT FROM OLD.host_member_id
        OR NEW.post_id IS DISTINCT FROM OLD.post_id
        OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
        RAISE EXCEPTION 'gb_group_buy does not allow changes to immutable fields';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER gb_group_buy_guard_update
    BEFORE UPDATE ON gb_group_buy
    FOR EACH ROW EXECUTE FUNCTION gb_group_buy_guard_update();
