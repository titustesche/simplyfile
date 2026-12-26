package de.titus.simplyfile.e2e;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.util.JSONObjectUtils;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Local stand-in for Auth0, so the scenarios need neither an account, a secret nor internet access.
 * <p>
 * It speaks just enough OpenID Connect for the real login of the application to work, but signs
 * the current {@link User} in without asking for a password.
 */
final class FakeAuth0 {

    private static final String CLIENT_ID = "simplyfile-e2e";

    static final User MAX = new User("auth0|max", "Max Mustermann", "max@example.com");
    static final User ERIKA = new User("auth0|erika", "Erika Mustermann", "erika@example.com");

    record User(String id, String name, String email) { }

    private record Login(User user, String nonce) { }

    private static final FakeAuth0 INSTANCE = new FakeAuth0();

    private final Map<String, Login> codes = new ConcurrentHashMap<>();
    private final Map<String, User> accessTokens = new ConcurrentHashMap<>();
    private final RSAKey key;
    private final String issuer;

    private volatile User currentUser = MAX;

    private FakeAuth0() {
        try {
            key = new RSAKeyGenerator(2048).keyID("e2e").generate();

            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            issuer = "http://localhost:" + server.getAddress().getPort() + "/";
            server.createContext("/authorize", this::authorize);
            server.createContext("/oauth/token", this::token);
            server.createContext("/userinfo", this::userInfo);
            server.createContext("/jwks", exchange -> json(exchange, new JWKSet(key.toPublicJWK()).toJSONObject()));
            server.start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Registered as "okta", the name the Okta starter uses for the real Auth0. */
    static ClientRegistration clientRegistration() {
        String issuer = INSTANCE.issuer;
        return ClientRegistration.withRegistrationId("okta")
                .clientId(CLIENT_ID)
                .clientSecret("not-a-real-secret")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "profile", "email")
                .issuerUri(issuer)
                .authorizationUri(issuer + "authorize")
                .tokenUri(issuer + "oauth/token")
                .userInfoUri(issuer + "userinfo")
                .userNameAttributeName("sub")
                .jwkSetUri(issuer + "jwks")
                .build();
    }

    /** Whoever logs in from now on is this user. */
    static void signInAs(User user) {
        INSTANCE.currentUser = user;
    }

    private void authorize(HttpExchange exchange) throws IOException {
        MultiValueMap<String, String> query =
                UriComponentsBuilder.fromUri(exchange.getRequestURI()).build().getQueryParams();
        String code = UUID.randomUUID().toString();
        codes.put(code, new Login(currentUser, decode(query.getFirst("nonce"))));

        // The state is passed on exactly as it arrived, still URL encoded
        exchange.getResponseHeaders().set(
                "Location",
                decode(query.getFirst("redirect_uri")) + "?code=" + code + "&state=" + query.getFirst("state")
        );
        exchange.sendResponseHeaders(302, -1);
        exchange.close();
    }

    private void token(HttpExchange exchange) throws IOException {
        String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String code = UriComponentsBuilder.newInstance().query(form).build().getQueryParams().getFirst("code");
        Login login = code == null ? null : codes.remove(code);
        if (login == null) {
            exchange.sendResponseHeaders(400, -1);
            exchange.close();
            return;
        }

        String accessToken = UUID.randomUUID().toString();
        accessTokens.put(accessToken, login.user());
        json(exchange, Map.of(
                "access_token", accessToken,
                "token_type", "Bearer",
                "expires_in", 3600,
                "scope", "openid profile email",
                "id_token", idToken(login)
        ));
    }

    private void userInfo(HttpExchange exchange) throws IOException {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        User user = header == null ? null : accessTokens.get(header.replaceFirst("^Bearer ", ""));
        if (user == null) {
            exchange.sendResponseHeaders(401, -1);
            exchange.close();
            return;
        }
        json(exchange, Map.of("sub", user.id(), "name", user.name(), "email", user.email()));
    }

    private String idToken(Login login) {
        Instant now = Instant.now();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                new JWTClaimsSet.Builder()
                        .issuer(issuer)
                        .audience(CLIENT_ID)
                        .subject(login.user().id())
                        .claim("nonce", login.nonce())
                        .claim("name", login.user().name())
                        .claim("email", login.user().email())
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(now.plusSeconds(3600)))
                        .build()
        );
        try {
            jwt.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return jwt.serialize();
    }

    private static String decode(String value) {
        return value == null ? null : URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static void json(HttpExchange exchange, Map<String, Object> body) throws IOException {
        byte[] bytes = JSONObjectUtils.toJSONString(body).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
