package com.personalfinance;

import java.io.IOException;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** One instance is one browser: it keeps its own cookies. */
public class ApiClient {

    private static final String CSRF_COOKIE = "XSRF-TOKEN";

    private final String baseUrl;
    private final CookieManager cookies = new CookieManager();
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();
    private final Map<String, String> extraHeaders = new LinkedHashMap<>();

    public ApiClient(int port) {
        this.baseUrl = "http://localhost:" + port;
    }

    /** Registers a user with a unique e-mail and logs in. */
    public static ApiClient loggedIn(int port) {
        var client = new ApiClient(port);
        var email = "user-" + UUID.randomUUID() + "@example.com";
        var register = client.postJson("/api/auth/register",
                "{\"name\":\"Test\",\"email\":\"" + email + "\",\"password\":\"senha-segura\"}");
        if (register.statusCode() != 201) {
            throw new IllegalStateException("Registration failed: " + register.statusCode());
        }
        var login = client.postForm("/api/auth/login", Map.of("email", email, "password", "senha-segura"));
        if (login.statusCode() != 204) {
            throw new IllegalStateException("Login failed: " + login.statusCode());
        }
        return client;
    }

    public HttpResponse<String> get(String path) {
        return send(request(path).GET().build());
    }

    public HttpResponse<String> postJson(String path, String json) {
        return send(request(path).header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", csrfToken())
                .POST(BodyPublishers.ofString(json)).build());
    }

    public HttpResponse<String> putJson(String path, String json) {
        return send(request(path).header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", csrfToken())
                .PUT(BodyPublishers.ofString(json)).build());
    }

    public HttpResponse<String> delete(String path) {
        return send(request(path).header("X-XSRF-TOKEN", csrfToken()).DELETE().build());
    }

    public HttpResponse<String> postForm(String path, Map<String, String> fields) {
        var body = fields.entrySet().stream()
                .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
                .collect(Collectors.joining("&"));
        return send(request(path).header("Content-Type", "application/x-www-form-urlencoded")
                .header("X-XSRF-TOKEN", csrfToken())
                .POST(BodyPublishers.ofString(body)).build());
    }

    public HttpResponse<String> postWithoutCsrf(String path) {
        return send(request(path).POST(BodyPublishers.noBody()).build());
    }

    public Optional<HttpCookie> cookie(String name) {
        return cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals(name)).findFirst();
    }

    /** Plants a cookie as if the browser already had it, e.g. to replay an old session id. */
    public void setCookie(String name, String value) {
        var cookie = new HttpCookie(name, value);
        cookie.setVersion(0); // version 1 would be sent in the old RFC 2965 format, which the server ignores
        cookie.setPath("/");
        cookies.getCookieStore().add(URI.create(baseUrl), cookie);
    }

    /** Sends this header with every later request, e.g. {@code X-Forwarded-Proto} as a proxy would. */
    public ApiClient withHeader(String name, String value) {
        extraHeaders.put(name, value);
        return this;
    }

    private String csrfToken() {
        if (cookie(CSRF_COOKIE).isEmpty()) {
            get("/api/auth/me");
        }
        return cookie(CSRF_COOKIE).orElseThrow(() -> new IllegalStateException("No XSRF-TOKEN cookie")).getValue();
    }

    private HttpRequest.Builder request(String path) {
        var builder = HttpRequest.newBuilder(URI.create(baseUrl + path));
        extraHeaders.forEach(builder::header);
        return builder;
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return client.send(request, BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
