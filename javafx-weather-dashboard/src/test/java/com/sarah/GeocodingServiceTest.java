package com.sarah;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpClient.Version;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;

import org.junit.Test;

public class GeocodingServiceTest {

    @Test
    public void nullSearchQueryThrowsIllegalArgumentException() {
        // Arrange
        GeocodingService service = new GeocodingService();

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> service.searchLocations(null));
    }

    @Test
    public void blankSearchQueryThrowsIllegalArgumentException() {
        // Arrange
        GeocodingService service = new GeocodingService();

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> service.searchLocations("   "));
    }

    @Test
    public void parseLocationsCreatesLocationFromValidJson() throws Exception {
        // Arrange
        GeocodingService service = new GeocodingService();
        String json = "{"
                + "\"results\":[{\"name\":\"Boston\",\"admin1\":\"Massachusetts\","
                + "\"country\":\"United States\",\"latitude\":42.3601,"
                + "\"longitude\":-71.0589,\"timezone\":\"America/New_York\"}]"
                + "}";

        // Act
        List<Location> locations = invokeParseLocations(service, json);

        // Assert
        assertEquals(1, locations.size());
        assertEquals("Boston", locations.get(0).getName());
        assertEquals("Massachusetts", locations.get(0).getRegion());
        assertEquals("United States", locations.get(0).getCountry());
        assertEquals(42.3601, locations.get(0).getLatitude(), 0.0);
        assertEquals(-71.0589, locations.get(0).getLongitude(), 0.0);
        assertEquals("America/New_York", locations.get(0).getTimezone());
    }

    @Test
    public void parseLocationsReturnsEmptyListWhenResultsAreMissing() throws Exception {
        // Arrange
        GeocodingService service = new GeocodingService();

        // Act
        List<Location> locations = invokeParseLocations(service, "{}");

        // Assert
        assertEquals(0, locations.size());
    }

    @Test
    public void parseLocationsThrowsIOExceptionForApiError() throws Exception {
        // Arrange
        GeocodingService service = new GeocodingService();
        String json = "{\"error\":true,\"reason\":\"Invalid location query\"}";

        // Act & Assert
        IOException exception = assertThrows(IOException.class,
                () -> invokeParseLocations(service, json));
        assertEquals("Geocoding API error: Invalid location query", exception.getMessage());
    }

    @Test
    public void parseLocationsUsesDefaultsForMissingOptionalFields() throws Exception {
        GeocodingService service = new GeocodingService();

        List<Location> locations = invokeParseLocations(service,
                "{\"results\":[{\"name\":\"Boston\",\"latitude\":42.36,\"longitude\":-71.06}]}");

        assertEquals(1, locations.size());
        assertEquals("", locations.get(0).getRegion());
        assertEquals("", locations.get(0).getCountry());
        assertEquals("", locations.get(0).getTimezone());
    }

    @Test
    public void parseLocationsReturnsEmptyListForNullResults() throws Exception {
        GeocodingService service = new GeocodingService();

        assertEquals(0, invokeParseLocations(service, "{\"results\":null}").size());
    }

    @Test
    public void parseLocationsRejectsNonArrayResults() throws Exception {
        GeocodingService service = new GeocodingService();

        IOException exception = assertThrows(IOException.class,
                () -> invokeParseLocations(service, "{\"results\":{}}"));
        assertEquals("Geocoding API returned an invalid results field.", exception.getMessage());
    }

    @Test
    public void parseLocationsRejectsNonObjectResult() throws Exception {
        GeocodingService service = new GeocodingService();

        IOException exception = assertThrows(IOException.class,
                () -> invokeParseLocations(service, "{\"results\":[42]}"));
        assertEquals("Geocoding API returned an invalid location.", exception.getMessage());
    }

    @Test
    public void parseLocationsRejectsMissingRequiredNameAndCoordinates() throws Exception {
        GeocodingService service = new GeocodingService();

        IOException missingName = assertThrows(IOException.class,
                () -> invokeParseLocations(service,
                        "{\"results\":[{\"latitude\":1,\"longitude\":2}]}"));
        assertEquals("Geocoding API response is missing name.", missingName.getMessage());

        IOException emptyName = assertThrows(IOException.class,
                () -> invokeParseLocations(service,
                        "{\"results\":[{\"name\":\"\",\"latitude\":1,\"longitude\":2}]}"));
        assertEquals("Geocoding API response is missing name.", emptyName.getMessage());

        IOException missingLatitude = assertThrows(IOException.class,
                () -> invokeParseLocations(service,
                        "{\"results\":[{\"name\":\"Boston\",\"longitude\":2}]}"));
        assertEquals("Geocoding API response is missing latitude.", missingLatitude.getMessage());

        IOException missingLongitude = assertThrows(IOException.class,
                () -> invokeParseLocations(service,
                        "{\"results\":[{\"name\":\"Boston\",\"latitude\":1}]}"));
        assertEquals("Geocoding API response is missing longitude.", missingLongitude.getMessage());
    }

    @Test
    public void parseLocationsWrapsMalformedJsonInIOException() throws Exception {
        GeocodingService service = new GeocodingService();

        IOException exception = assertThrows(IOException.class,
                () -> invokeParseLocations(service, "{"));
        assertEquals("Could not parse the geocoding API response.", exception.getMessage());
    }

    @Test
    public void parseLocationsUsesDefaultReasonForApiErrorWithoutReason() throws Exception {
        GeocodingService service = new GeocodingService();

        IOException exception = assertThrows(IOException.class,
                () -> invokeParseLocations(service, "{\"error\":true}"));
        assertEquals("Geocoding API error: Unknown API error", exception.getMessage());
    }

    @Test
    public void searchLocationsSendsEncodedQueryAndParsesResponse() throws Exception {
        StubHttpClient httpClient = new StubHttpClient(200,
                "{\"results\":[{\"name\":\"New York\",\"latitude\":40.7,\"longitude\":-74.0}]}");
        GeocodingService service = new GeocodingService(httpClient);

        List<Location> locations = service.searchLocations("  New York  ");

        assertEquals(1, locations.size());
        assertEquals("New York", locations.get(0).getName());
        assertEquals("GET", httpClient.request.method());
        assertEquals("name=New+York&count=10&language=en&format=json",
                httpClient.request.uri().getRawQuery());
    }

    @Test
    public void searchLocationsThrowsIOExceptionForHttpError() {
        GeocodingService service = new GeocodingService(new StubHttpClient(503, ""));

        IOException exception = assertThrows(IOException.class,
                () -> service.searchLocations("Boston"));
        assertEquals("Geocoding request failed with HTTP status 503.", exception.getMessage());
    }

    @SuppressWarnings("unchecked")
    private List<Location> invokeParseLocations(GeocodingService service, String json)
            throws Exception {
        try {
            Method method = GeocodingService.class.getDeclaredMethod("parseLocations", String.class);
            method.setAccessible(true);
            return (List<Location>) method.invoke(service, json);
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof IOException) {
                throw (IOException) cause;
            }
            throw exception;
        }
    }

    private static final class StubHttpClient extends HttpClient {
        private final int statusCode;
        private final String body;
        private HttpRequest request;

        private StubHttpClient(int statusCode, String body) {
            this.statusCode = statusCode;
            this.body = body;
        }

        @Override
        public Optional<CookieHandler> cookieHandler() {
            return Optional.empty();
        }

        @Override
        public Optional<Duration> connectTimeout() {
            return Optional.empty();
        }

        @Override
        public Redirect followRedirects() {
            return Redirect.NEVER;
        }

        @Override
        public Optional<ProxySelector> proxy() {
            return Optional.empty();
        }

        @Override
        public SSLContext sslContext() {
            return null;
        }

        @Override
        public SSLParameters sslParameters() {
            return new SSLParameters();
        }

        @Override
        public Optional<Authenticator> authenticator() {
            return Optional.empty();
        }

        @Override
        public Version version() {
            return Version.HTTP_1_1;
        }

        @Override
        public Optional<Executor> executor() {
            return Optional.empty();
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> bodyHandler) {
            this.request = request;
            return (HttpResponse<T>) new StubHttpResponse(statusCode, body, request);
        }

        @Override
        public <T> CompletableFuture<HttpResponse<T>> sendAsync(
                HttpRequest request, HttpResponse.BodyHandler<T> bodyHandler) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <T> CompletableFuture<HttpResponse<T>> sendAsync(
                HttpRequest request,
                HttpResponse.BodyHandler<T> bodyHandler,
                HttpResponse.PushPromiseHandler<T> pushPromiseHandler) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class StubHttpResponse implements HttpResponse<String> {
        private final int statusCode;
        private final String body;
        private final HttpRequest request;

        private StubHttpResponse(int statusCode, String body, HttpRequest request) {
            this.statusCode = statusCode;
            this.body = body;
            this.request = request;
        }

        @Override
        public int statusCode() {
            return statusCode;
        }

        @Override
        public HttpRequest request() {
            return request;
        }

        @Override
        public Optional<HttpResponse<String>> previousResponse() {
            return Optional.empty();
        }

        @Override
        public HttpHeaders headers() {
            return HttpHeaders.of(Map.of(), (name, value) -> true);
        }

        @Override
        public String body() {
            return body;
        }

        @Override
        public Optional<SSLSession> sslSession() {
            return Optional.empty();
        }

        @Override
        public URI uri() {
            return request.uri();
        }

        @Override
        public Version version() {
            return Version.HTTP_1_1;
        }
    }
}
