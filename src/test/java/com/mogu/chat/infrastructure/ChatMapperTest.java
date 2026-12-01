package com.mogu.chat.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.mogu.chat.domain.ChatMessage;
import com.mogu.chat.domain.ChatMessageType;
import com.mogu.chat.domain.ChatRoom;
import com.mogu.chat.domain.ChatRoomMember;
import com.mogu.chat.domain.ChatRoomStatus;
import com.mogu.common.auth.MemberId;
import com.mogu.common.groupbuy.GroupId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ChatMapperTest {
    private final ChatMapper mapper = new ChatMapper();
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID GROUP = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID ROOM = UUID.fromString("00000000-0000-4000-8000-000000000003");
    private static final UUID MEMBER = UUID.fromString("00000000-0000-4000-8000-000000000004");
    private static final UUID KEY = UUID.fromString("00000000-0000-4000-8000-000000000005");
    private static final Instant CREATED = Instant.parse("2026-12-01T00:00:00.123456Z");
    private static final Instant ENDED = Instant.parse("2026-12-01T01:00:00.654321Z");

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("방 엔티티의 모든 필드를 도메인으로 복원한다")
    void mapsRoomToDomain(boolean ended) {
        // given
        var entity = new ChatRoomJpaEntity();
        entity.id = ID;
        entity.groupId = GROUP;
        entity.status = ended ? ChatRoomStatus.CLOSED : ChatRoomStatus.OPEN;
        entity.lastSeq = 19L;
        entity.createdAt = CREATED;
        entity.closedAt = ended ? ENDED : null;
        // when
        var actual = mapper.toDomain(entity);
        // then
        assertThat(actual.id()).isEqualTo(ID);
        assertThat(actual.groupId()).isEqualTo(new GroupId(GROUP));
        assertThat(actual.status()).isEqualTo(ended ? ChatRoomStatus.CLOSED : ChatRoomStatus.OPEN);
        assertThat(actual.lastSeq()).isEqualTo(19L);
        assertThat(actual.createdAt()).isEqualTo(CREATED);
        assertThat(actual.closedAt()).isEqualTo(ended ? ENDED : null);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("방 도메인의 모든 필드를 엔티티로 변환한다")
    void mapsRoomToJpaEntity(boolean ended) {
        // given
        var domain = ChatRoom.reconstitute(
                ID,
                new GroupId(GROUP),
                ended ? ChatRoomStatus.CLOSED : ChatRoomStatus.OPEN,
                19,
                CREATED,
                ended ? ENDED : null);
        // when
        var actual = mapper.toJpaEntity(domain);
        // then
        assertThat(actual.id).isEqualTo(ID);
        assertThat(actual.groupId).isEqualTo(GROUP);
        assertThat(actual.status).isEqualTo(ended ? ChatRoomStatus.CLOSED : ChatRoomStatus.OPEN);
        assertThat(actual.lastSeq).isEqualTo(19L);
        assertThat(actual.createdAt).isEqualTo(CREATED);
        assertThat(actual.closedAt).isEqualTo(ended ? ENDED : null);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("참여 구간 엔티티의 모든 필드를 도메인으로 복원한다")
    void mapsRoomMemberToDomain(boolean ended) {
        // given
        var entity = new ChatRoomMemberJpaEntity();
        entity.id = ID;
        entity.roomId = ROOM;
        entity.memberId = MEMBER;
        entity.firstVisibleSeq = 12L;
        entity.joinedAt = CREATED;
        entity.leftAt = ended ? ENDED : null;
        // when
        var actual = mapper.toDomain(entity);
        // then
        assertThat(actual.id()).isEqualTo(ID);
        assertThat(actual.roomId()).isEqualTo(ROOM);
        assertThat(actual.memberId()).isEqualTo(new MemberId(MEMBER));
        assertThat(actual.firstVisibleSeq()).isEqualTo(12L);
        assertThat(actual.joinedAt()).isEqualTo(CREATED);
        assertThat(actual.leftAt()).isEqualTo(ended ? ENDED : null);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("참여 구간 도메인의 모든 필드를 엔티티로 변환한다")
    void mapsRoomMemberToJpaEntity(boolean ended) {
        // given
        var domain = new ChatRoomMember(ID, ROOM, new MemberId(MEMBER), 12, CREATED, ended ? ENDED : null);
        // when
        var actual = mapper.toJpaEntity(domain);
        // then
        assertThat(actual.id).isEqualTo(ID);
        assertThat(actual.roomId).isEqualTo(ROOM);
        assertThat(actual.memberId).isEqualTo(MEMBER);
        assertThat(actual.firstVisibleSeq).isEqualTo(12L);
        assertThat(actual.joinedAt).isEqualTo(CREATED);
        assertThat(actual.leftAt).isEqualTo(ended ? ENDED : null);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("메시지 엔티티의 모든 필드를 도메인으로 복원한다")
    void mapsMessageToDomain(boolean ended) {
        // given
        var entity = new ChatMessageJpaEntity();
        entity.id = ID;
        entity.roomId = ROOM;
        entity.seq = 13L;
        entity.senderId = ended ? null : MEMBER;
        entity.type = ended ? ChatMessageType.SYSTEM : ChatMessageType.TEXT;
        entity.content = ended ? null : "hello";
        entity.clientMessageKey = ended ? null : KEY;
        entity.sentAt = CREATED;
        entity.hiddenForAll = ended;
        // when
        var actual = mapper.toDomain(entity);
        // then
        assertThat(actual.id()).isEqualTo(ID);
        assertThat(actual.roomId()).isEqualTo(ROOM);
        assertThat(actual.seq()).isEqualTo(13L);
        assertThat(actual.senderId()).isEqualTo(ended ? null : new MemberId(MEMBER));
        assertThat(actual.type()).isEqualTo(ended ? ChatMessageType.SYSTEM : ChatMessageType.TEXT);
        assertThat(actual.content()).isEqualTo(ended ? null : "hello");
        assertThat(actual.clientMessageKey()).isEqualTo(ended ? null : KEY);
        assertThat(actual.sentAt()).isEqualTo(CREATED);
        assertThat(actual.hiddenForAll()).isEqualTo(ended);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("메시지 도메인의 모든 필드를 엔티티로 변환한다")
    void mapsMessageToJpaEntity(boolean ended) {
        // given
        var domain = new ChatMessage(
                ID,
                ROOM,
                13,
                ended ? null : new MemberId(MEMBER),
                ended ? ChatMessageType.SYSTEM : ChatMessageType.TEXT,
                ended ? null : "hello",
                ended ? null : KEY,
                CREATED,
                ended);
        // when
        var actual = mapper.toJpaEntity(domain);
        // then
        assertThat(actual.id).isEqualTo(ID);
        assertThat(actual.roomId).isEqualTo(ROOM);
        assertThat(actual.seq).isEqualTo(13L);
        assertThat(actual.senderId).isEqualTo(ended ? null : MEMBER);
        assertThat(actual.type).isEqualTo(ended ? ChatMessageType.SYSTEM : ChatMessageType.TEXT);
        assertThat(actual.content).isEqualTo(ended ? null : "hello");
        assertThat(actual.clientMessageKey).isEqualTo(ended ? null : KEY);
        assertThat(actual.sentAt).isEqualTo(CREATED);
        assertThat(actual.hiddenForAll).isEqualTo(ended);
    }
}
