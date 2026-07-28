package com.nextstop.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProvinceRepository extends JpaRepository<Province, UUID> {
    List<Province> findAllByOrderBySortOrderAsc();

    Optional<Province> findByAdcode(String adcode);
}
