package com.nextstop.job;

import com.nextstop.catalog.City;
import com.nextstop.catalog.CityRepository;
import com.nextstop.catalog.PlacePhotoRepository;
import com.nextstop.catalog.PlaceRepository;
import com.nextstop.catalog.Province;
import com.nextstop.catalog.ProvinceRepository;
import com.nextstop.provider.AmapDistrictClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogSyncPersistenceTest {
    @Mock ProvinceRepository provinces;
    @Mock CityRepository cities;
    @Mock PlaceRepository places;
    @Mock PlacePhotoRepository photos;

    @Test
    void updatesProviderFieldsByAdcodeAndPreservesEditorialFields() {
        Province province = new Province("440000", "广东省", "广东", 19);
        City city = new City(
                province, "440100", "广州",
                new BigDecimal("113.0"), new BigDecimal("23.0"));
        city.updateEditorial("人工维护的描述", "https://image.example/guangzhou.jpg", "秋季");

        when(provinces.findByAdcode("440000")).thenReturn(Optional.of(province));
        when(cities.findByAdcode("440100")).thenReturn(Optional.of(city));
        CatalogSyncPersistence service =
                new CatalogSyncPersistence(provinces, cities, places, photos);
        Instant fetchedAt = Instant.parse("2026-07-28T03:00:00Z");
        AmapDistrictClient.NationalCatalog catalog =
                new AmapDistrictClient.NationalCatalog(
                        List.of(new AmapDistrictClient.ProvinceFact(
                                "440000", "广东省",
                                new BigDecimal("113.2"), new BigDecimal("23.1"),
                                List.of(new AmapDistrictClient.CityFact(
                                        "440100", "广州市",
                                        new BigDecimal("113.264499"),
                                        new BigDecimal("23.130061"))))),
                        fetchedAt);

        CatalogSyncPersistence.DirectorySyncResult result =
                service.upsertNationalCatalog(catalog);

        assertThat(result.updatedProvinces()).isOne();
        assertThat(result.updatedCities()).isOne();
        assertThat(city.getName()).isEqualTo("广州市");
        assertThat(city.getLongitude()).isEqualByComparingTo("113.264499");
        assertThat(city.getUpdatedAt()).isEqualTo(fetchedAt);
        assertThat(city.getDescription()).isEqualTo("人工维护的描述");
        assertThat(city.getImageUrl()).isEqualTo("https://image.example/guangzhou.jpg");
        assertThat(city.getRecommendedSeasons()).isEqualTo("秋季");
        verify(cities, never()).save(any());
    }

    @Test
    void createsNewProvinceAndCityUsingAdcodeAsLookupKey() {
        when(provinces.findByAdcode("450000")).thenReturn(Optional.empty());
        when(provinces.save(any(Province.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(cities.findByAdcode("450100")).thenReturn(Optional.empty());
        CatalogSyncPersistence service =
                new CatalogSyncPersistence(provinces, cities, places, photos);
        AmapDistrictClient.NationalCatalog catalog =
                new AmapDistrictClient.NationalCatalog(
                        List.of(new AmapDistrictClient.ProvinceFact(
                                "450000", "广西壮族自治区", null, null,
                                List.of(new AmapDistrictClient.CityFact(
                                        "450100", "南宁市", null, null)))),
                        Instant.parse("2026-07-28T03:00:00Z"));

        CatalogSyncPersistence.DirectorySyncResult result =
                service.upsertNationalCatalog(catalog);

        assertThat(result.createdProvinces()).isOne();
        assertThat(result.createdCities()).isOne();
        ArgumentCaptor<Province> provinceCaptor = ArgumentCaptor.forClass(Province.class);
        verify(provinces).save(provinceCaptor.capture());
        assertThat(provinceCaptor.getValue().getAdcode()).isEqualTo("450000");
        assertThat(provinceCaptor.getValue().getShortName()).isEqualTo("广西");
        ArgumentCaptor<City> cityCaptor = ArgumentCaptor.forClass(City.class);
        verify(cities).save(cityCaptor.capture());
        assertThat(cityCaptor.getValue().getAdcode()).isEqualTo("450100");
        assertThat(cityCaptor.getValue().getProvince()).isSameAs(provinceCaptor.getValue());
    }
}
