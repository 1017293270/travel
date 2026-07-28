package com.nextstop.vote;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DestinationVoteRepository extends JpaRepository<DestinationVote, UUID> {
    @EntityGraph(attributePaths = {"member", "city", "city.province"})
    List<DestinationVote> findByRoomIdAndVoteRound(UUID roomId, int voteRound);

    @EntityGraph(attributePaths = {"member", "city"})
    List<DestinationVote> findByRoomIdAndMemberIdAndVoteRound(UUID roomId, UUID memberId, int voteRound);

    Optional<DestinationVote> findByRoomIdAndMemberIdAndCityIdAndVoteRound(
            UUID roomId, UUID memberId, UUID cityId, int voteRound);
}
