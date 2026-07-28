package com.nextstop.vote;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VoteSubmissionRepository extends JpaRepository<VoteSubmission, UUID> {
    @EntityGraph(attributePaths = "member")
    List<VoteSubmission> findByRoomIdAndVoteRound(UUID roomId, int voteRound);

    Optional<VoteSubmission> findByRoomIdAndMemberIdAndVoteRound(UUID roomId, UUID memberId, int voteRound);
}
