package com.example.coffee.orderevent.infrastructure.http;

import com.example.coffee.orderevent.dto.ExternalPlatformOrderRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@RequiredArgsConstructor
public class ExternalPlatformHttpClient implements ExternalPlatformClient {

    private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final RestClient restClient;
    private final ExternalPlatformClientProperties properties;

    @Override
    public int send(Long orderId, ExternalPlatformOrderRequest request) {
        try {
            ResponseEntity<Void> response = restClient.post()
                    .uri(properties.orderCompletedPath())
                    .header(IDEMPOTENCY_KEY_HEADER, orderId.toString())
                    .header(HttpHeaders.CONTENT_TYPE, "application/json")
                    .body(request)
                    .retrieve()
                    .onStatus(
                            status -> status.is4xxClientError(),
                            (httpRequest, httpResponse) -> {
                                throw new ExternalPlatformNonRetryableException(
                                        "External platform rejected the request. status="
                                                + httpResponse.getStatusCode().value()
                                );
                            }
                    )
                    .onStatus(
                            status -> status.is5xxServerError(),
                            (httpRequest, httpResponse) -> {
                                throw new ExternalPlatformRetryableException(
                                        "External platform is unavailable. status="
                                                + httpResponse.getStatusCode().value()
                                );
                            }
                    )
                    .toBodilessEntity();
            return response.getStatusCode().value();
        } catch (ExternalPlatformNonRetryableException | ExternalPlatformRetryableException exception) {
            throw exception;
        } catch (ResourceAccessException exception) {
            throw new ExternalPlatformRetryableException(
                    "External platform request timed out or failed to connect.",
                    exception
            );
        } catch (RestClientException exception) {
            throw new ExternalPlatformRetryableException(
                    "External platform request failed.",
                    exception
            );
        }
    }
}
