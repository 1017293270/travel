package com.nextstop.room;

import com.nextstop.avatar.MemberAvatar;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class RoomDtos {
    private RoomDtos() {}

    public record CreateRoomRequest(
            @NotBlank @Size(max = 120) String name,
            @NotNull @FutureOrPresent LocalDate startDate,
            @NotNull LocalDate endDate,
            @Min(0) @Max(10_000_000) int budget,
            @NotBlank @Size(max = 40) String displayName,
            @NotBlank @Size(max = 80) String departureCity
    ) {}

    public record JoinRoomRequest(
            @NotBlank @Size(max = 40) String displayName,
            @NotBlank @Size(max = 80) String departureCity
    ) {}

    public record PreferenceRequest(
            @NotNull Pace pace,
            @NotNull @Size(min = 1, max = 10) List<@NotBlank @Size(max = 40) String> interests
    ) {}

    public record UpdateMemberRequest(
            @NotBlank @Size(max = 40) String displayName
    ) {}

    public record MemberDto(
            UUID id,
            String displayName,
            String departureCity,
            String color,
            String avatarUrl,
            Long avatarVersion,
            String role,
            String pace,
            List<String> interests,
            boolean preferencesCompleted,
            Instant joinedAt
    ) {
        static MemberDto from(
                TripMember member,
                boolean revealPrivateFields,
                MemberAvatar.AvatarInfo avatar
        ) {
            MemberPreference preference = member.getPreference();
            return new MemberDto(
                    member.getId(),
                    member.getDisplayName(),
                    revealPrivateFields ? member.getDepartureCity() : null,
                    member.getColor(),
                    revealPrivateFields && avatar != null ? avatar.avatarUrl() : null,
                    revealPrivateFields && avatar != null ? avatar.version() : null,
                    member.getRole().name().toLowerCase(),
                    revealPrivateFields && preference != null
                            ? preference.getPace().name().toLowerCase() : null,
                    revealPrivateFields && preference != null
                            ? preference.getInterests() : List.of(),
                    member.preferencesCompleted(),
                    member.getJoinedAt()
            );
        }
    }

    public record RoomDto(
            String code,
            String name,
            LocalDate startDate,
            LocalDate endDate,
            int budget,
            String status,
            UUID currentMemberId,
            int voteRound,
            List<MemberDto> members
    ) {}
}
