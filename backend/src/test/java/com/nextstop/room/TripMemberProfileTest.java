package com.nextstop.room;

import com.nextstop.auth.UserSession;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TripMemberProfileTest {
    @Test
    void nicknameCanBeChangedInsideItsRoomAndIsNormalized() {
        TripMember member = member();

        member.rename("  小夏  ");

        assertThat(member.getDisplayName()).isEqualTo("小夏");
    }

    @Test
    void blankNicknameIsRejectedByTheDomain() {
        TripMember member = member();

        assertThatThrownBy(() -> member.rename("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static TripMember member() {
        UserSession session = new UserSession("a".repeat(64));
        TripRoom room = new TripRoom(
                "TRIP01",
                "周末去走走",
                LocalDate.of(2026, 8, 1),
                LocalDate.of(2026, 8, 3),
                4_000,
                null
        );
        return new TripMember(
                room,
                session,
                "阿禾",
                "上海",
                "#2E4A45",
                MemberRole.OWNER
        );
    }
}
