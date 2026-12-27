package io.papermc.hangar.components.images.service;

import java.util.Locale;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.message.BasicHeader;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ImageProxyServiceTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "Connection", "Keep-Alive", "Proxy-Authenticate", "Proxy-Authorization", "TE", "Trailer",
        "Transfer-Encoding", "Upgrade", "Set-Cookie", "Content-Security-Policy"
    })
    void shouldFilterUpstreamHeadersCaseInsensitively(final String name) throws Exception {
        final CloseableHttpClient client = mock(CloseableHttpClient.class);
        final CloseableHttpResponse response = mock(CloseableHttpResponse.class);
        when(client.execute(any(HttpGet.class))).thenReturn(response);
        when(response.getCode()).thenReturn(200);
        when(response.getFirstHeader(HttpHeaders.CONTENT_TYPE)).thenReturn(new BasicHeader(HttpHeaders.CONTENT_TYPE, "image/svg+xml"));
        when(response.getHeaders()).thenReturn(new Header[] {
            new BasicHeader(name, "blocked"),
            new BasicHeader(name.toLowerCase(Locale.ROOT), "blocked"),
            new BasicHeader(name.toUpperCase(Locale.ROOT), "blocked"),
            new BasicHeader(HttpHeaders.CACHE_CONTROL, "max-age=3600")
        });

        try (final ImageProxyService.ProxiedImage image = new ImageProxyService(client).proxyImage("https://93.184.216.34/image", null)) {
            assertNull(image.headers().getFirst(name));
            assertEquals("max-age=3600", image.headers().getFirst(HttpHeaders.CACHE_CONTROL));
        }
    }
}
