package de.titus.simplyfile.e2e;

import de.titus.simplyfile.database.FileRepository;
import de.titus.simplyfile.database.dtos.FileDTO;
import io.cucumber.java.Before;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * State and backend access shared by the step definitions of one scenario.
 * Every scenario starts without any files and with Max logged in.
 */
public class World {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    FileRepository repository;

    private final Map<String, FileDTO> files = new HashMap<>();
    private final Map<String, byte[]> contents = new HashMap<>();

    // Holds the session and the CSRF token, like the cookies of a browser
    private CookieManager cookies = new CookieManager();

    @Before(order = 0)
    public void removeAllFiles() {
        repository.deleteAll();
        TempDirectories.clear(CucumberSpringConfiguration.STORAGE);
        logIn(FakeAuth0.MAX);
    }

    String baseUrl() {
        return "http://localhost:" + port;
    }

    String linkOf(UUID id) {
        return baseUrl() + "/file/" + id;
    }

    /** Logs the API client in as this user. Browser logins that follow use the same user. */
    void logIn(FakeAuth0.User user) {
        FakeAuth0.signInAs(user);
        logOut();
        visit("/oauth2/authorization/okta", HttpClient.Redirect.NORMAL, 200);
    }

    /** Forgets the session of the API client. It still gets a CSRF token, like any visitor. */
    void logOut() {
        cookies = new CookieManager();
        // The start page redirects to the login. Following that would log the client in again.
        visit("/", HttpClient.Redirect.NEVER, 302);
    }

    /** Sends the cookies and the CSRF header like the frontend does, but does not follow redirects. */
    RestClient client() {
        return RestClient.builder()
                .baseUrl(baseUrl())
                .requestFactory(new JdkClientHttpRequestFactory(httpClient(HttpClient.Redirect.NEVER)))
                .requestInterceptor((request, body, execution) -> {
                    csrfToken().ifPresent(token -> request.getHeaders().set("X-XSRF-TOKEN", token));
                    return execution.execute(request, body);
                })
                .build();
    }

    /** A logged in client that lacks the CSRF header, like a request forged by another site. */
    RestClient clientWithoutCsrfToken() {
        return RestClient.builder()
                .baseUrl(baseUrl())
                .requestFactory(new JdkClientHttpRequestFactory(httpClient(HttpClient.Redirect.NEVER)))
                .build();
    }

    private Optional<String> csrfToken() {
        return cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
                .map(HttpCookie::getValue)
                .findFirst();
    }

    private void visit(String path, HttpClient.Redirect redirect, int expectedStatus) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + path)).build();
        try {
            HttpResponse<Void> response =
                    httpClient(redirect).send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() != expectedStatus) {
                throw new AssertionError("Visiting " + path + " ended with status " + response.statusCode());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private HttpClient httpClient(HttpClient.Redirect redirect) {
        return HttpClient.newBuilder().cookieHandler(cookies).followRedirects(redirect).build();
    }

    /** Uploads over the API. Returns the created file, or nothing if the backend rejected it. */
    FileDTO upload(String filename, String type, byte[] content, ResponseRecorder recorder) {
        return upload(filename, type, content, List.of(), recorder);
    }

    FileDTO upload(String filename, String type, byte[] content, List<String> tags, ResponseRecorder recorder) {
        HttpHeaders partHeaders = new HttpHeaders();
        partHeaders.setContentType(MediaType.parseMediaType(type));

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new HttpEntity<>(new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        }, partHeaders));
        tags.forEach(tag -> body.add("tags", tag));

        FileDTO uploaded = client().post()
                .uri("/file/upload")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .exchange((request, response) -> {
                    recorder.record(response.getStatusCode(), response.getHeaders(), null);
                    return response.getStatusCode().is2xxSuccessful() ? response.bodyTo(FileDTO.class) : null;
                });

        if (uploaded != null) {
            files.put(filename, uploaded);
            contents.put(filename, content);
        }
        return uploaded;
    }

    /** The file that was uploaded under this name last. */
    FileDTO file(String filename) {
        FileDTO file = files.get(filename);
        if (file == null) throw new AssertionError("No file named " + filename + " was uploaded in this scenario");
        return file;
    }

    byte[] contentOf(String filename) {
        file(filename);
        return contents.get(filename);
    }

    List<Path> storedObjects() {
        return TempDirectories.list(CucumberSpringConfiguration.STORAGE);
    }

    /** Receives status, headers and (optionally) the raw body of a backend response. */
    interface ResponseRecorder {
        ResponseRecorder NONE = (status, headers, body) -> { };

        void record(HttpStatusCode status, HttpHeaders headers, byte[] body);
    }
}
