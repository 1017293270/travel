package com.nextstop.catalog;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps both database phases short. No provider call is allowed from this class.
 */
@Service
public class PlaceVerificationStore {
    private final PlaceRepository places;
    private final TrustedDomainRepository trustedDomains;
    private final PlaceSourceSnapshotRepository snapshots;
    private final PlaceContentRevisionRepository revisions;
    private final ObjectMapper mapper;

    public PlaceVerificationStore(
            PlaceRepository places,
            TrustedDomainRepository trustedDomains,
            PlaceSourceSnapshotRepository snapshots,
            PlaceContentRevisionRepository revisions,
            ObjectMapper mapper
    ) {
        this.places = places;
        this.trustedDomains = trustedDomains;
        this.snapshots = snapshots;
        this.revisions = revisions;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public PlaceVerificationContext load(UUID placeId) {
        Place place = places.findWithCityById(placeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个地点"));
        City city = place.getCity();
        List<String> domains = trustedDomains.findEnabledForCity(city.getId()).stream()
                .map(TrustedDomain::getDomain)
                .distinct()
                .toList();
        return new PlaceVerificationContext(
                place.getId(),
                place.getName(),
                city.getId(),
                city.getName(),
                domains
        );
    }

    @Transactional
    public UUID persist(UUID placeId, NormalizedVerification verification) {
        Place place = places.findById(placeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个地点"));
        String citationsJson = writeJson(verification.citations());
        String contentJson = writeJson(Map.of(
                "summary", verification.summary(),
                "trusted", verification.trusted(),
                "requestId", verification.requestId() == null ? "" : verification.requestId()
        ));
        String normalizedSnapshotJson = writeJson(Map.of(
                "summary", verification.summary(),
                "citations", verification.citations(),
                "trusted", verification.trusted(),
                "requestId", verification.requestId() == null ? "" : verification.requestId(),
                "verifiedAt", verification.verifiedAt().toString()
        ));

        snapshots.save(new PlaceSourceSnapshot(
                place,
                PlaceVerificationService.PROVIDER,
                normalizedSnapshotJson,
                verification.verifiedAt()
        ));
        PlaceContentRevision revision = revisions.save(new PlaceContentRevision(
                place,
                PlaceVerificationService.AUTHOR_TYPE,
                verification.status(),
                contentJson,
                citationsJson,
                verification.verifiedAt()
        ));
        return revision.getId();
    }

    private String writeJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("无法保存联网核验结果", exception);
        }
    }
}
