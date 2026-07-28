package com.nextstop.catalog;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class PlacePhotoRepositoryTest {
    @Autowired
    ProvinceRepository provinces;

    @Autowired
    CityRepository cities;

    @Autowired
    PlaceRepository places;

    @Autowired
    PlacePhotoRepository photos;

    @Test
    void findsAndDeletesPhotosThroughThePlaceAssociation() {
        Province province = provinces.save(new Province(
                "990000", "测试省", "测试", 99));
        City city = cities.save(new City(
                province,
                "990100",
                "测试市",
                new BigDecimal("116.397428"),
                new BigDecimal("39.909230")));
        Place place = places.save(new Place(
                city,
                "AMAP",
                "test-provider-place-id",
                "测试景点",
                PlaceCategory.ATTRACTION,
                "AMAP"));
        photos.saveAll(List.of(
                new PlacePhoto(place, "https://example.com/second.jpg", "AMAP", 1),
                new PlacePhoto(place, "https://example.com/first.jpg", "AMAP", 0)));

        assertThat(photos.findByPlaceIdOrderBySortOrderAsc(place.getId()))
                .extracting(PlacePhoto::getUrl)
                .containsExactly(
                        "https://example.com/first.jpg",
                        "https://example.com/second.jpg");

        assertThat(photos.deleteByPlaceId(place.getId())).isEqualTo(2);
        photos.flush();

        assertThat(photos.findByPlaceIdOrderBySortOrderAsc(place.getId()))
                .isEmpty();
    }
}
