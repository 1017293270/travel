package com.nextstop.avatar;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface MemberAvatarRepository extends JpaRepository<MemberAvatarEntity, UUID> {
    Optional<MemberAvatarEntity> findByMemberId(UUID memberId);
}
