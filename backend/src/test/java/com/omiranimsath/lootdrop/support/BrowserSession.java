package com.omiranimsath.lootdrop.support;

import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.RestTestClient.RequestHeadersSpec;
import org.springframework.test.web.servlet.client.RestTestClient.ResponseSpec;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/**
 * Calls the running app the way the frontend in a browser tab will: it keeps the cookies the
 * server sets (the session and the CSRF token) and sends them back, and copies the CSRF token
 * cookie into the {@code X-XSRF-TOKEN} header.
 */
public final class BrowserSession {

    public static final String CSRF_COOKIE = "XSRF-TOKEN";
    public static final String CSRF_HEADER = "X-XSRF-TOKEN";

    private final RestTestClient client;
    private final Map<String, String> cookies = new LinkedHashMap<>();
    private final Map<String, String> headers = new LinkedHashMap<>();

    public BrowserSession(RestTestClient client) {
        this.client = client;
    }

    /** A new tab that has made its first request, so it holds a CSRF token, but is not signed in. */
    public static BrowserSession open(RestTestClient client) {
        BrowserSession browser = new BrowserSession(client);
        browser.get("/me");
        return browser;
    }

    /** Registers an account and signs in with it. */
    public static BrowserSession signedIn(RestTestClient client, String email, String password) {
        BrowserSession browser = open(client);
        browser.postJson("/auth/register", Map.of("email", email, "password", password, "displayName", "Tester"))
                .expectStatus().isCreated();
        browser.signIn(email, password).expectStatus().isNoContent();
        return browser;
    }

    /** Sends this header with every request from now on, as a proxy in front of the API would. */
    public BrowserSession withHeader(String name, String value) {
        headers.put(name, value);
        return this;
    }

    public ResponseSpec signIn(String email, String password) {
        return postForm("/auth/login", Map.of("email", email, "password", password));
    }

    public ResponseSpec get(String uri) {
        return send(client.get().uri(uri));
    }

    public ResponseSpec post(String uri) {
        return send(client.post().uri(uri));
    }

    public ResponseSpec postJson(String uri, Object body) {
        return send(client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).body(body));
    }

    public ResponseSpec patchJson(String uri, Object body) {
        return send(client.patch().uri(uri).contentType(MediaType.APPLICATION_JSON).body(body));
    }

    public ResponseSpec deleteJson(String uri, Object body) {
        return send(client.method(HttpMethod.DELETE).uri(uri).contentType(MediaType.APPLICATION_JSON).body(body));
    }

    public ResponseSpec postForm(String uri, Map<String, String> fields) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        fields.forEach(form::add);
        return send(client.post().uri(uri).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form));
    }

    public @Nullable String cookie(String name) {
        return cookies.get(name);
    }

    private ResponseSpec send(RequestHeadersSpec<?> request) {
        cookies.forEach(request::cookie);
        headers.forEach(request::header);
        String csrfToken = cookies.get(CSRF_COOKIE);
        if (csrfToken != null) {
            request.header(CSRF_HEADER, csrfToken);
        }
        ResponseSpec response = request.exchange();
        response.returnResult().getResponseCookies().forEach((name, values) -> remember(values.getLast()));
        return response;
    }

    private void remember(ResponseCookie cookie) {
        // A cookie with Max-Age=0 is the server asking the browser to delete it.
        if (cookie.getMaxAge().isZero()) {
            cookies.remove(cookie.getName());
        } else {
            cookies.put(cookie.getName(), cookie.getValue());
        }
    }
}
