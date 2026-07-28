package com.nextstop.job;

import com.nextstop.common.ApiException;
import com.nextstop.provider.AmapDistrictClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NationalCatalogRefreshQueueTest {
    @Mock SyncJobRepository jobs;
    @Mock AmapDistrictClient amap;

    @Test
    void unconfiguredProviderReturnsExplicitStateAndDoesNotQueueFakeData() {
        when(amap.configured()).thenReturn(false);
        NationalCatalogRefreshQueue queue = new NationalCatalogRefreshQueue(jobs, amap);

        assertThatThrownBy(queue::queue)
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(exception.getMessage()).contains("PROVIDER_NOT_CONFIGURED");
                });
        verify(jobs, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
