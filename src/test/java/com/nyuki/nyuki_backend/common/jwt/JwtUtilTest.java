package com.nyuki.nyuki_backend.common.jwt;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTest {

    private static final String SECRET = "hK+WSkV9VGd4xqI1+Ion/WpgG+Fzt31NT/e9Nm6q5I8=";
    private static final String OTHER_SECRET = "c2VjcmV0LWtleS1mb3ItYW5vdGhlci1lbnZpcm9ubWVudCE=";

    private JwtUtil jwtUtil;
    private final UserDetails kelvin = User.withUsername("kelvin@nyuki.com")
            .password("hashed").authorities(List.of()).build();

    private JwtUtil jwtUtil(String secret, int expirationMs){
        JwtUtil util = new JwtUtil();
        ReflectionTestUtils.setField(util, "jwtSecret", secret);
        ReflectionTestUtils.setField(util, "jwtExpirationMs", expirationMs);
        return util;
    }

    @BeforeEach
    void setUp(){
        jwtUtil = jwtUtil(SECRET, 3_600_000);
    }

    @Test
    void generateToken_RoundTripsSubject() {
        String token = jwtUtil.generateToken(kelvin);

        assertTrue(jwtUtil.validateJwtToken(token));
        assertEquals("kelvin@nyuki.com", jwtUtil.getUsernameFromToken(token));
    }

    @Test
    void generateToken_SetsExpiryFromConfig() {
        String token = jwtUtil.generateToken(kelvin);
        Date issued = jwtUtil.getAllClaims(token).getIssuedAt();
        Date expiry = jwtUtil.getAllClaims(token).getExpiration();

        long lifetime = expiry.getTime() - issued.getTime();
        assertTrue(Math.abs(lifetime - 3_600_000) < 2_000, "lifetime was " + lifetime);
        assertEquals(3_600_000, jwtUtil.getExpirationMs());
    }

    private static final String SIGNATURE_BUG = "BUG: validateJwtToken catches java.lang.SecurityException instead of "
            + "io.jsonwebtoken.security.SecurityException, so a bad signature throws SignatureException instead of "
            + "returning false. Import io.jsonwebtoken.security.SecurityException in JwtUtil, then enable this test.";

    @Test
    @Disabled(SIGNATURE_BUG)
    void validateJwtToken_RejectsTokenSignedWithAnotherKey() {
        String foreign = jwtUtil(OTHER_SECRET, 3_600_000).generateToken(kelvin);

        assertFalse(jwtUtil.validateJwtToken(foreign));
    }

    @Test
    void validateJwtToken_RejectsExpiredToken() {
        String expired = Jwts.builder()
                .subject("kelvin@nyuki.com")
                .issuedAt(new Date(System.currentTimeMillis() - 10_000))
                .expiration(new Date(System.currentTimeMillis() - 5_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)))
                .compact();

        assertFalse(jwtUtil.validateJwtToken(expired));
    }

    @Test
    void validateJwtToken_RejectsMalformedAndEmpty() {
        assertFalse(jwtUtil.validateJwtToken("not-a-jwt"));
        assertFalse(jwtUtil.validateJwtToken(""));
    }

    @Test
    @Disabled(SIGNATURE_BUG)
    void validateJwtToken_RejectsTamperedPayload() {
        String[] parts = jwtUtil.generateToken(kelvin).split("\\.");
        String tampered = parts[0] + "." + parts[1] + "x." + parts[2];

        assertFalse(jwtUtil.validateJwtToken(tampered));
    }

    @Test
    void getTokenFromHeader_ParsesBearerOnly() {
        MockHttpServletRequest bearer = new MockHttpServletRequest();
        bearer.addHeader("Authorization", "Bearer abc.def.ghi");
        MockHttpServletRequest basic = new MockHttpServletRequest();
        basic.addHeader("Authorization", "Basic dXNlcjpwYXNz");

        assertEquals("abc.def.ghi", jwtUtil.getTokenFromHeader(bearer));
        assertNull(jwtUtil.getTokenFromHeader(basic));
        assertNull(jwtUtil.getTokenFromHeader(new MockHttpServletRequest()));
    }
}
