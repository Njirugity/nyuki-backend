package com.nyuki.nyuki_backend;

import com.jayway.jsonpath.JsonPath;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Exercises the full stack (security filter, controllers, validation, exception handler, Postgres)
 * through MockMvc. Each test runs in a transaction that is rolled back afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private String register(String userName, String email) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userName": "%s", "email": "%s", "password": "Password12!"}
                                """.formatted(userName, email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder request, String token){
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private String createGoal(String token, String title) throws Exception {
        String body = mockMvc.perform(authed(post("/api/v1/goals"), token)
                        .content("""
                                {"title": "%s", "priority": "HIGH"}
                                """.formatted(title)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    // ---- auth ----

    @Test
    void register_ReturnsTokenAndUser() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userName": "Kelvin", "email": "kelvin@nyuki.com", "password": "Password12!"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("kelvin@nyuki.com"))
                .andExpect(jsonPath("$.user.password").doesNotExist());
    }

    @Test
    void register_DuplicateEmail_Returns409() throws Exception {
        register("Kelvin", "kelvin@nyuki.com");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userName": "Kelvin2", "email": "kelvin@nyuki.com", "password": "Password12!"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("User with this email already exists"));
    }

    @Test
    void register_InvalidPayload_Returns400WithMessage() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userName": "Kelvin", "email": "kelvin@nyuki.com", "password": "short"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Password must be at least 8 characters long"));
    }

    @Test
    void login_Success_ReturnsToken() throws Exception {
        register("Kelvin", "kelvin@nyuki.com");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "kelvin@nyuki.com", "password": "Password12!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.userName").value("Kelvin"));
    }

    @Test
    void login_WrongPassword_Returns401() throws Exception {
        register("Kelvin", "kelvin@nyuki.com");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "kelvin@nyuki.com", "password": "WrongPass1!"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    // ---- security ----

    @Test
    void protectedEndpoint_WithoutToken_Returns401() throws Exception {
        mockMvc.perform(get("/api/v1/goals")).andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_WithGarbageToken_Returns401() throws Exception {
        mockMvc.perform(get("/api/v1/goals").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_WithTokenSignedByAnotherKey_Returns401() throws Exception {
        register("Kelvin", "kelvin@nyuki.com");
        String forged = Jwts.builder()
                .subject("kelvin@nyuki.com")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode("c2VjcmV0LWtleS1mb3ItYW5vdGhlci1lbnZpcm9ubWVudCE=")))
                .compact();

        mockMvc.perform(get("/api/v1/goals").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    // ---- goals ----

    @Test
    void goals_CrudRoundTrip() throws Exception {
        String token = register("Kelvin", "kelvin@nyuki.com");
        String goalId = createGoal(token, "Run 10km");

        mockMvc.perform(authed(get("/api/v1/goals/" + goalId), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Run 10km"))
                .andExpect(jsonPath("$.status").value("NOT_STARTED"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        mockMvc.perform(authed(patch("/api/v1/goals/" + goalId), token)
                        .content("""
                                {"status": "ACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.title").value("Run 10km"));

        mockMvc.perform(authed(get("/api/v1/goals"), token).param("search", "10KM"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        mockMvc.perform(authed(delete("/api/v1/goals/" + goalId), token))
                .andExpect(status().isNoContent());
        mockMvc.perform(authed(get("/api/v1/goals/" + goalId), token))
                .andExpect(status().isNotFound());
    }

    @Test
    void goals_MissingTitle_Returns400() throws Exception {
        String token = register("Kelvin", "kelvin@nyuki.com");

        mockMvc.perform(authed(post("/api/v1/goals"), token)
                        .content("""
                                {"priority": "HIGH"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Title required"));
    }

    @Test
    void goals_OtherUsersGoal_Returns404() throws Exception {
        String kelvin = register("Kelvin", "kelvin@nyuki.com");
        String njeri = register("Njeri", "njeri@nyuki.com");
        String goalId = createGoal(kelvin, "Run 10km");

        mockMvc.perform(authed(get("/api/v1/goals/" + goalId), njeri))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Goal not found"));
        mockMvc.perform(authed(delete("/api/v1/goals/" + goalId), njeri))
                .andExpect(status().isNotFound());
        mockMvc.perform(authed(get("/api/v1/goals"), njeri))
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    // ---- tasks & dashboard ----

    @Test
    void tasks_DueDateBeforeStartDate_Returns400() throws Exception {
        String token = register("Kelvin", "kelvin@nyuki.com");

        mockMvc.perform(authed(post("/api/v1/tasks"), token)
                        .content("""
                                {"title": "Morning run", "priority": "LOW",
                                 "startDate": "2026-10-02T08:00:00Z", "dueDate": "2026-10-01T08:00:00Z"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Due date cannot be before start date"));
    }

    @Test
    void tasks_LinkedToGoal_ShowUpInDashboard() throws Exception {
        String token = register("Kelvin", "kelvin@nyuki.com");
        String goalId = createGoal(token, "Run 10km");

        mockMvc.perform(authed(post("/api/v1/tasks"), token)
                        .content("""
                                {"title": "Morning run", "priority": "LOW", "status": "COMPLETED", "goalId": "%s"}
                                """.formatted(goalId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.goalId").value(goalId))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        mockMvc.perform(authed(get("/api/v1/dashboard"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskCountDto.totalTasks").value(1))
                .andExpect(jsonPath("$.taskCountDto.completedTasks").value(1))
                .andExpect(jsonPath("$.goalCountDto.totalGoals").value(1));
    }

    @Test
    void tasks_WithOtherUsersGoal_Returns404() throws Exception {
        String kelvin = register("Kelvin", "kelvin@nyuki.com");
        String njeri = register("Njeri", "njeri@nyuki.com");
        String goalId = createGoal(kelvin, "Run 10km");

        mockMvc.perform(authed(post("/api/v1/tasks"), njeri)
                        .content("""
                                {"title": "Sneaky task", "priority": "LOW", "goalId": "%s"}
                                """.formatted(goalId)))
                .andExpect(status().isNotFound());
    }
}
