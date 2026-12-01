CREATE TABLE pay_group_account (
    group_id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE pay_payment_request (
    id UUID PRIMARY KEY,
    kind TEXT NOT NULL CHECK (kind IN ('ORIGINAL', 'DIFFERENCE')),
    group_type TEXT NOT NULL CHECK (group_type IN ('DELIVERY', 'GROUP_PURCHASE', 'SUBSCRIPTION')),
    group_id UUID NOT NULL,
    post_id UUID,
    participation_id UUID NOT NULL,
    member_id UUID NOT NULL,
    source_event_id UUID,
    cycle_date DATE,
    original_request_id UUID REFERENCES pay_payment_request(id),
    amount BIGINT NOT NULL CHECK (amount > 0),
    deadline TIMESTAMPTZ NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('OPEN', 'SUCCEEDED', 'EXPIRED')),
    expiry_reason TEXT CHECK (expiry_reason IN ('PARTICIPANT_UNPAID', 'SYSTEM', 'DISSOLVED', 'PARTICIPATION_ENDED')),
    close_reason TEXT CHECK (close_reason IN ('DISSOLVED', 'PARTICIPATION_ENDED')),
    reopened BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    finalized_at TIMESTAMPTZ,
    refund_required BOOLEAN NOT NULL,
    version BIGINT NOT NULL,
    CHECK ((group_type = 'SUBSCRIPTION' AND cycle_date IS NOT NULL AND source_event_id IS NULL
                AND post_id IS NULL AND kind = 'ORIGINAL')
        OR (group_type <> 'SUBSCRIPTION' AND source_event_id IS NOT NULL AND post_id IS NOT NULL AND cycle_date IS NULL)),
    CHECK ((kind = 'DIFFERENCE' AND original_request_id IS NOT NULL)
        OR (kind = 'ORIGINAL' AND original_request_id IS NULL)),
    CHECK ((status = 'EXPIRED' AND expiry_reason IS NOT NULL)
        OR (status <> 'EXPIRED' AND expiry_reason IS NULL)),
    CHECK ((status = 'OPEN' AND finalized_at IS NULL) OR (status <> 'OPEN' AND finalized_at IS NOT NULL))
);
CREATE UNIQUE INDEX pay_request_source_event_unique ON pay_payment_request(source_event_id) WHERE source_event_id IS NOT NULL;
CREATE UNIQUE INDEX pay_request_subscription_unique ON pay_payment_request(participation_id, cycle_date) WHERE group_type = 'SUBSCRIPTION';
CREATE UNIQUE INDEX pay_request_difference_unique ON pay_payment_request(original_request_id) WHERE kind = 'DIFFERENCE';
CREATE INDEX pay_request_group_idx ON pay_payment_request(group_id);

CREATE TABLE pay_payment_attempt (
    id UUID PRIMARY KEY,
    request_id UUID NOT NULL REFERENCES pay_payment_request(id),
    amount BIGINT NOT NULL CHECK (amount > 0),
    status TEXT NOT NULL CHECK (status IN ('REQUESTED', 'SUCCEEDED', 'DECLINED', 'SYSTEM_ERROR', 'UNKNOWN', 'NOT_PAID')),
    created_at TIMESTAMPTZ NOT NULL,
    resolved_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX pay_attempt_succeeded_unique ON pay_payment_attempt(request_id) WHERE status = 'SUCCEEDED';
CREATE UNIQUE INDEX pay_attempt_in_progress_unique ON pay_payment_attempt(request_id) WHERE status IN ('REQUESTED', 'UNKNOWN');
CREATE INDEX pay_attempt_request_idx ON pay_payment_attempt(request_id);

CREATE TABLE pay_payment_history (
    id UUID PRIMARY KEY,
    target_type TEXT NOT NULL CHECK (target_type IN ('REQUEST', 'ATTEMPT')),
    target_id UUID NOT NULL,
    event_type TEXT NOT NULL CHECK (event_type IN ('REQUEST_OPENED', 'REQUEST_FINALIZED', 'ATTEMPT_STARTED', 'ATTEMPT_RESULT_RECORDED', 'CLOSE_REQUESTED', 'REQUEST_REOPENED')),
    previous_state TEXT,
    next_state TEXT NOT NULL,
    reason TEXT,
    occurred_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE pay_participation_closure (
    participation_id UUID PRIMARY KEY,
    group_id UUID NOT NULL,
    reason TEXT NOT NULL CHECK (reason IN ('MEMBER_WITHDRAWN', 'SANCTIONED', 'EXPELLED')),
    source_event_id UUID NOT NULL UNIQUE,
    occurred_at TIMESTAMPTZ NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL
);

CREATE FUNCTION pay_reject_record_mutation() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% is append-only: % is forbidden', TG_TABLE_NAME, TG_OP;
END;
$$;
CREATE TRIGGER pay_history_immutable BEFORE UPDATE OR DELETE ON pay_payment_history
    FOR EACH ROW EXECUTE FUNCTION pay_reject_record_mutation();
CREATE TRIGGER pay_closure_immutable BEFORE UPDATE OR DELETE ON pay_participation_closure
    FOR EACH ROW EXECUTE FUNCTION pay_reject_record_mutation();


CREATE FUNCTION pay_protect_payment_request() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'pay_payment_request DELETE is forbidden';
    END IF;
    IF ROW(NEW.id, NEW.kind, NEW.group_type, NEW.group_id, NEW.post_id, NEW.participation_id,
           NEW.member_id, NEW.source_event_id, NEW.cycle_date, NEW.original_request_id, NEW.amount, NEW.created_at)
       IS DISTINCT FROM
       ROW(OLD.id, OLD.kind, OLD.group_type, OLD.group_id, OLD.post_id, OLD.participation_id,
           OLD.member_id, OLD.source_event_id, OLD.cycle_date, OLD.original_request_id, OLD.amount, OLD.created_at) THEN
        RAISE EXCEPTION 'pay_payment_request immutable fields cannot change';
    END IF;
    IF OLD.status <> 'OPEN' AND ROW(NEW.status, NEW.expiry_reason, NEW.finalized_at)
       IS DISTINCT FROM ROW(OLD.status, OLD.expiry_reason, OLD.finalized_at) THEN
        RAISE EXCEPTION 'pay_payment_request final result cannot change';
    END IF;
    IF OLD.refund_required AND NEW.refund_required IS DISTINCT FROM TRUE THEN
        RAISE EXCEPTION 'pay_payment_request refund_required cannot be cleared';
    END IF;
    IF OLD.close_reason IS NOT NULL AND NEW.close_reason IS DISTINCT FROM OLD.close_reason THEN
        RAISE EXCEPTION 'pay_payment_request close_reason cannot change';
    END IF;
    IF OLD.reopened AND NEW.reopened IS DISTINCT FROM TRUE THEN
        RAISE EXCEPTION 'pay_payment_request reopened cannot be cleared';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER pay_request_protected BEFORE UPDATE OR DELETE ON pay_payment_request
    FOR EACH ROW EXECUTE FUNCTION pay_protect_payment_request();

CREATE FUNCTION pay_protect_payment_attempt() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'pay_payment_attempt DELETE is forbidden';
    END IF;
    IF ROW(NEW.id, NEW.request_id, NEW.amount, NEW.created_at)
       IS DISTINCT FROM ROW(OLD.id, OLD.request_id, OLD.amount, OLD.created_at) THEN
        RAISE EXCEPTION 'pay_payment_attempt immutable fields cannot change';
    END IF;
    IF NOT (NEW.status = OLD.status
        OR (OLD.status = 'REQUESTED' AND NEW.status IN ('SUCCEEDED', 'DECLINED', 'SYSTEM_ERROR', 'UNKNOWN'))
        OR (OLD.status = 'UNKNOWN' AND NEW.status IN ('SUCCEEDED', 'NOT_PAID'))) THEN
        RAISE EXCEPTION 'pay_payment_attempt invalid status transition';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER pay_attempt_protected BEFORE UPDATE OR DELETE ON pay_payment_attempt
    FOR EACH ROW EXECUTE FUNCTION pay_protect_payment_attempt();

CREATE FUNCTION pay_validate_new_attempt() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    request_status TEXT;
    request_close_reason TEXT;
    request_amount BIGINT;
BEGIN
    IF NEW.status IS DISTINCT FROM 'REQUESTED' THEN
        RAISE EXCEPTION 'pay_payment_attempt must start as REQUESTED';
    END IF;
    SELECT status, close_reason, amount INTO request_status, request_close_reason, request_amount
        FROM pay_payment_request WHERE id = NEW.request_id FOR UPDATE;
    IF NOT FOUND OR request_status IS DISTINCT FROM 'OPEN' OR request_close_reason IS NOT NULL THEN
        RAISE EXCEPTION 'pay_payment_attempt requires an OPEN request without close_reason';
    END IF;
    IF NEW.amount IS DISTINCT FROM request_amount THEN
        RAISE EXCEPTION 'pay_payment_attempt amount must match request amount';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER pay_attempt_insert_validated BEFORE INSERT ON pay_payment_attempt
    FOR EACH ROW EXECUTE FUNCTION pay_validate_new_attempt();

CREATE FUNCTION pay_validate_success_consistency() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    payment_request_id UUID;
    request_status TEXT;
    request_refund_required BOOLEAN;
    request_close_reason TEXT;
    success_count BIGINT;
BEGIN
    IF TG_TABLE_NAME = 'pay_payment_attempt' THEN
        payment_request_id := NEW.request_id;
    ELSE
        payment_request_id := NEW.id;
    END IF;
    -- Read the final row, not the intermediate state captured by this deferred trigger.
    SELECT status, refund_required, close_reason INTO request_status, request_refund_required, request_close_reason
        FROM pay_payment_request WHERE id = payment_request_id FOR UPDATE;
    SELECT count(*) INTO success_count FROM pay_payment_attempt
        WHERE request_id = payment_request_id AND status = 'SUCCEEDED';
    IF success_count > 0 AND NOT (request_status = 'SUCCEEDED'
            OR (request_status = 'EXPIRED' AND request_refund_required)) THEN
        RAISE EXCEPTION 'pay_payment_request success requires SUCCEEDED or EXPIRED with refund_required';
    END IF;
    IF request_status = 'SUCCEEDED' AND request_close_reason IS NOT NULL THEN
        RAISE EXCEPTION 'pay_payment_request SUCCEEDED requires no close_reason';
    END IF;
    IF request_status = 'SUCCEEDED' AND success_count <> 1 THEN
        RAISE EXCEPTION 'pay_payment_request SUCCEEDED requires exactly one successful attempt';
    END IF;
    RETURN NULL;
END;
$$;
CREATE CONSTRAINT TRIGGER pay_attempt_success_consistent
    AFTER INSERT OR UPDATE ON pay_payment_attempt DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION pay_validate_success_consistency();
CREATE CONSTRAINT TRIGGER pay_request_success_consistent
    AFTER INSERT OR UPDATE ON pay_payment_request DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION pay_validate_success_consistency();
