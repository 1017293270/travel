package com.nextstop.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {
    Optional<UserSession> findByTokenHash(String tokenHash);

    @Modifying
    @Query(value = """
            delete from user_session session
            where session.last_seen_at < :cutoff
              and not exists (
                  select 1 from trip_member member where member.session_id = session.id
              )
              and not exists (
                  select 1 from trip_room room where room.created_by_session_id = session.id
              )
            """, nativeQuery = true)
    int deleteUnusedBefore(Instant cutoff);
}
