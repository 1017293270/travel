package com.nextstop.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AmapDistrictClientTest {
    @Test
    void requestsAndParsesProvincePrefectureAndDirectAdminCatalog() {
        ProviderRestClientFactory factory =
                new ProviderRestClientFactory(new ObjectMapper().findAndRegisterModules());
        RestClient.Builder builder = factory.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AmapDistrictClient client = new AmapDistrictClient("test-key", builder);

        server.expect(requestTo(startsWith(
                        "https://restapi.amap.com/v3/config/district")))
                .andExpect(queryParam("key", "test-key"))
                .andExpect(queryParam("keywords", "%E4%B8%AD%E5%9B%BD"))
                .andExpect(queryParam("subdistrict", "2"))
                .andExpect(queryParam("extensions", "base"))
                .andRespond(withSuccess("""
                        {
                          "status": "1",
                          "info": "OK",
                          "infocode": "10000",
                          "districts": [{
                            "adcode": "100000",
                            "name": "中华人民共和国",
                            "level": "country",
                            "districts": [
                              {
                                "adcode": "440000",
                                "name": "广东省",
                                "center": "113.266887,23.133306",
                                "level": "province",
                                "districts": [
                                  {
                                    "adcode": "440100",
                                    "name": "广州市",
                                    "center": "113.264499,23.130061",
                                    "level": "city"
                                  },
                                  {
                                    "adcode": "440300",
                                    "name": "深圳市",
                                    "center": "114.057939,22.543527",
                                    "level": "city"
                                  }
                                ]
                              },
                              {
                                "adcode": "110000",
                                "name": "北京市",
                                "center": "116.407387,39.904179",
                                "level": "province",
                                "districts": [
                                  {
                                    "adcode": "110101",
                                    "name": "东城区",
                                    "level": "district"
                                  }
                                ]
                              }
                            ]
                          }]
                        }
                        """, MediaType.APPLICATION_JSON));

        AmapDistrictClient.NationalCatalog catalog = client.fetchNationalCatalog();

        assertThat(catalog.provinces()).hasSize(2);
        AmapDistrictClient.ProvinceFact guangdong = catalog.provinces().get(0);
        assertThat(guangdong.adcode()).isEqualTo("440000");
        assertThat(guangdong.cities())
                .extracting(AmapDistrictClient.CityFact::adcode)
                .containsExactly("440100", "440300");
        assertThat(guangdong.cities().get(0).longitude())
                .isEqualByComparingTo("113.264499");

        AmapDistrictClient.ProvinceFact beijing = catalog.provinces().get(1);
        assertThat(beijing.cities()).singleElement().satisfies(city -> {
            assertThat(city.adcode()).isEqualTo("110000");
            assertThat(city.name()).isEqualTo("北京市");
            assertThat(city.latitude()).isEqualByComparingTo("39.904179");
        });
        server.verify();
    }

    @Test
    void rejectsMissingCredentialsWithoutCallingProvider() {
        ProviderRestClientFactory factory =
                new ProviderRestClientFactory(new ObjectMapper().findAndRegisterModules());
        AmapDistrictClient client = new AmapDistrictClient("", factory.builder());

        assertThatThrownBy(client::fetchNationalCatalog)
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(exception.getMessage()).contains("PROVIDER_NOT_CONFIGURED");
                });
    }
}
