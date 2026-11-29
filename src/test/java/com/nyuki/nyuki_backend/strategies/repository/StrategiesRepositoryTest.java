package com.nyuki.nyuki_backend.strategies.repository;

import com.nyuki.nyuki_backend.NyukiBackendApplication;
import com.nyuki.nyuki_backend.common.enums.Priority;
import com.nyuki.nyuki_backend.common.enums.ProgressStatus;
import com.nyuki.nyuki_backend.goals.entity.Goal;
import com.nyuki.nyuki_backend.strategies.entity.Strategy;
import com.nyuki.nyuki_backend.users.entity.Users;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = NyukiBackendApplication.class)
class StrategiesRepositoryTest {
    @Autowired
    private StrategiesRepository strategiesRepository;
    @Autowired
    private TestEntityManager testEntityManager;

    private Users user;
    private Users user2;
    private Goal fitness;
    private Goal career;
    private Strategy endurance;

    private final Pageable pageable = PageRequest.of(0, 10);

    @BeforeEach
    void setUp(){
        user = testEntityManager.persistAndFlush(createUser("Kelvin", "kelvin@nyuki.com"));
        user2 = testEntityManager.persistAndFlush(createUser("Njeri", "njeri@nyuki.com"));
        fitness = testEntityManager.persistAndFlush(createGoal("Get fit", user));
        career = testEntityManager.persistAndFlush(createGoal("Get a job", user));
        Goal njerisGoal = testEntityManager.persistAndFlush(createGoal("Learn piano", user2));

        endurance = testEntityManager.persistAndFlush(createStrategy("Build endurance", "Run three times a week", user, fitness));
        testEntityManager.persistAndFlush(createStrategy("Strength training", "Lift weights", user, fitness));
        testEntityManager.persistAndFlush(createStrategy("Networking", "Attend meetups", user, career));
        testEntityManager.persistAndFlush(createStrategy("Daily scales", null, user2, njerisGoal));
        testEntityManager.clear();
    }

    private Users createUser(String userName, String email){
        Users u = new Users();
        u.setUserName(userName);
        u.setEmail(email);
        u.setPassword("Password12!");
        return u;
    }

    private Goal createGoal(String title, Users owner){
        Goal g = new Goal();
        g.setTitle(title);
        g.setStartDate(Instant.now());
        g.setEndDate(Instant.now().plus(30, ChronoUnit.DAYS));
        g.setStatus(ProgressStatus.ACTIVE);
        g.setPriority(Priority.MEDIUM);
        g.setOwner(owner);
        return g;
    }

    private Strategy createStrategy(String title, String description, Users owner, Goal goal){
        Strategy s = new Strategy();
        s.setTitle(title);
        s.setDescription(description);
        s.setOwner(owner);
        s.setGoal(goal);
        return s;
    }

    @Test
    void searchByOwner_returnsOnlyOwnStrategies() {
        Page<Strategy> result = strategiesRepository.searchByOwner(user.getEmail(), null, null, pageable);
        assertEquals(3, result.getTotalElements());
    }

    @Test
    void searchByOwner_filtersByGoal() {
        Page<Strategy> result = strategiesRepository.searchByOwner(user.getEmail(), null, fitness.getId(), pageable);
        assertEquals(2, result.getTotalElements());
        assertTrue(result.getContent().stream().allMatch(s -> s.getGoal().getId().equals(fitness.getId())));
    }

    @Test
    void searchByOwner_searchesDescriptionIgnoringCase() {
        Page<Strategy> result = strategiesRepository.searchByOwner(user.getEmail(), "MEETUPS", null, pageable);
        assertEquals(1, result.getTotalElements());
        assertEquals("Networking", result.getContent().get(0).getTitle());
    }

    @Test
    void searchByOwner_newestFirst() {
        List<String> titles = strategiesRepository.searchByOwner(user.getEmail(), null, null, pageable)
                .getContent().stream().map(Strategy::getTitle).toList();
        assertEquals(List.of("Networking", "Strength training", "Build endurance"), titles);
    }

    @Test
    void findByIdAndOwnerEmail_rejectsOtherOwner() {
        assertTrue(strategiesRepository.findByIdAndOwnerEmail(endurance.getId(), user.getEmail()).isPresent());
        assertTrue(strategiesRepository.findByIdAndOwnerEmail(endurance.getId(), user2.getEmail()).isEmpty());
    }

    @Test
    void deletingGoal_cascadesToStrategies() {
        testEntityManager.getEntityManager()
                .createQuery("DELETE FROM Goal g WHERE g.id = :id")
                .setParameter("id", fitness.getId())
                .executeUpdate();
        testEntityManager.clear();

        assertEquals(1, strategiesRepository.searchByOwner(user.getEmail(), null, null, pageable).getTotalElements());
    }
}
