package com.mogu.chat.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChatDomainTest {
    private static final Instant NANOS = Instant.parse("2026-12-01T00:00:00.123456789Z");
    private static final Instant MICROS = Instant.parse("2026-12-01T00:00:00.123456Z");

    @Test
    @DisplayName("방 생성과 종료는 나노초를 버리고 종료를 반복해도 시각을 유지한다")
    void roomTimestampsAreTruncatedAndCloseIsIdempotent() {
        // given
        var groupId = new GroupId(UUID.randomUUID());
        var room = ChatRoom.open(groupId, NANOS);
        // when
        room.close(NANOS);
        room.close(NANOS.plusSeconds(1));
        // then
        assertThat(room.id()).isNotNull();
        assertThat(room.groupId()).isEqualTo(groupId);
        assertThat(room.createdAt()).isEqualTo(MICROS);
        assertThat(room.closedAt()).isEqualTo(MICROS);
        assertThat(room.status()).isEqualTo(ChatRoomStatus.CLOSED);
        assertThat(room.lastSeq()).isZero();
        assertThatThrownBy(room::nextSeq).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("참여 경계는 방의 마지막 순서이며 참여와 제외 시각은 마이크로초로 자른다")
    void membershipCapturesSequenceAndTruncatesTimestamps() {
        // given
        var room = ChatRoom.open(new GroupId(UUID.randomUUID()), NANOS);
        assertThat(room.isOpen()).isTrue();
        assertThat(room.closedAt()).isNull();
        room.nextSeq();
        room.nextSeq();
        var memberId = new MemberId(UUID.randomUUID());
        // when
        var joined = ChatRoomMember.join(room, memberId, NANOS);
        var left = joined.leave(NANOS.plusSeconds(1));
        // then
        assertThat(joined.roomId()).isEqualTo(room.id());
        assertThat(joined.memberId()).isEqualTo(memberId);
        assertThat(joined.firstVisibleSeq()).isEqualTo(2);
        assertThat(joined.joinedAt()).isEqualTo(MICROS);
        assertThat(joined.leftAt()).isNull();
        assertThat(left.leftAt()).isEqualTo(MICROS.plusSeconds(1));
        assertThat(left.leave(NANOS.plusSeconds(2))).isEqualTo(left);
        assertThat(left.id()).isEqualTo(joined.id());
    }

    @Test
    @DisplayName("텍스트 메시지는 원문을 유지하고 저장 시각의 나노초를 버린다")
    void textPreservesContentAndTruncatesTimestamp() {
        // given
        var roomId = UUID.randomUUID();
        var memberId = new MemberId(UUID.randomUUID());
        var key = UUID.randomUUID();
        // when
        var message = ChatMessage.text(roomId, 7, memberId, " hello ", key, NANOS);
        // then
        assertThat(message.id()).isNotNull();
        assertThat(message.roomId()).isEqualTo(roomId);
        assertThat(message.seq()).isEqualTo(7);
        assertThat(message.senderId()).isEqualTo(memberId);
        assertThat(message.clientMessageKey()).isEqualTo(key);
        assertThat(message.type()).isEqualTo(ChatMessageType.TEXT);
        assertThat(message.content()).isEqualTo(" hello ");
        assertThat(message.sentAt()).isEqualTo(MICROS);
        assertThat(message.hiddenForAll()).isFalse();
    }
}
