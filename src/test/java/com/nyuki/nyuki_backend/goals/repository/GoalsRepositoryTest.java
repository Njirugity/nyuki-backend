package com.nyuki.nyuki_backend.goals.repository;

import com.nyuki.nyuki_backend.NyukiBackendApplication;
import com.nyuki.nyuki_backend.analytics.dto.GoalCountDto;
import com.nyuki.nyuki_backend.analytics.dto.GoalSummaryDto;
import com.nyuki.nyuki_backend.analytics.dto.TaskCountByGoal;
import com.nyuki.nyuki_backend.common.enums.Priority;
import com.nyuki.nyuki_backend.common.enums.ProgressStatus;
import com.nyuki.nyuki_backend.goals.entity.Goal;
import com.nyuki.nyuki_backend.strategies.entity.Strategy;
import com.nyuki.nyuki_backend.tasks.entity.Task;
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
class GoalsRepositoryTest {
    @Autowired
    private GoalsRepository goalsRepository;
    @Autowired
    private TestEntityManager testEntityManager;

    private Users user;
    private Users user2;
    private Goal goal;
    private Goal goal2;

    private Strategy strategy;

    private Pageable pageable = PageRequest.of(0, 10);
    @BeforeEach
    void setup(){
        Instant now = Instant.now();
        Users user = createUser("Kelvin", "kelvin@nyuki.com", "demo123#");
        Users user2 = createUser("Njeri", "njeri@nyuki.com", "Password12!");

        this.user = testEntityManager.persistAndFlush(user);
        this.user2 = testEntityManager.persistAndFlush(user2);

        Goal goal = createGoal("Improve mental health", now, now.plus(30, ChronoUnit.DAYS), ProgressStatus.ACTIVE, Priority.MEDIUM, this.user);
        Goal goal2 = createGoal("Run 10km", now, now.plus(30, ChronoUnit.DAYS), ProgressStatus.ACTIVE, Priority.LOW, this.user);
        Goal goal3 = createGoal("Weekly grocery runs", now.minus(30, ChronoUnit.DAYS), now.minus(60, ChronoUnit.DAYS), ProgressStatus.COMPLETED, Priority.MEDIUM, this.user2);
        Goal goal4 = createGoal("Pass the AWS certification runs", now, now.plus(60, ChronoUnit.DAYS), ProgressStatus.NOT_STARTED, Priority.MEDIUM, this.user);
        Goal goal5 =  createGoal("Overdue Goal", now.minus(60, ChronoUnit.DAYS),now.minus(30, ChronoUnit.DAYS), ProgressStatus.PAUSED, Priority.MEDIUM, this.user);
        this.goal = testEntityManager.persistAndFlush(goal);
        this.goal2 = testEntityManager.persistAndFlush(goal2);

        testEntityManager.persistAndFlush(goal3);
        testEntityManager.persistAndFlush(goal4);
        testEntityManager.persistAndFlush(goal5);

        Strategy strategy = createStrategy("Build endurance", user, this.goal2);
        this.strategy = testEntityManager.persistAndFlush(strategy);

        createTask("Meditate in the morning", now.minus(2, ChronoUnit.DAYS), now.plus(3, ChronoUnit.DAYS), ProgressStatus.ACTIVE, Priority.MEDIUM, this.user, this.goal, null);
        createTask("Slow 2km evening run", now, now.plus(2, ChronoUnit.DAYS), ProgressStatus.COMPLETED, Priority.HIGH, this.user, this.goal2, this.strategy);

        createTask("Fix login bug", now, now.plus(1, ChronoUnit.DAYS), ProgressStatus.PAUSED, Priority.MEDIUM, this.user2, null, null);

        testEntityManager.flush();
        testEntityManager.clear();

    }
    private Users createUser(String userName, String email, String password){
        Users u = new Users();
        u.setUserName(userName);
        u.setEmail(email);
        u.setPassword(password);
        return u;
    }
    private Goal createGoal(String title, Instant start, Instant end, ProgressStatus status, Priority priority, Users users){
        Goal goal = new Goal();
        goal.setTitle(title);
        goal.setStartDate(start);
        goal.setEndDate(end);
        goal.setStatus(status);
        goal.setPriority(priority);
        goal.setOwner(users);
        return goal;
    }
    private Strategy createStrategy(String title, Users user, Goal goal){
        Strategy s = new Strategy();
        s.setTitle(title);
        s.setOwner(user);
        s.setGoal(goal);
        return s;
    }
    private void createTask(String title, Instant start, Instant end, ProgressStatus status, Priority priority,
                            Users users, Goal goal, Strategy strategy){
        Task task = new Task();
        task.setTitle(title);
        task.setStartDate(start);
        task.setDueDate(end);
        task.setStatus(status);
        task.setPriority(priority);
        task.setOwner(users);
        task.setGoal(goal);
        task.setStrategy(strategy);
        testEntityManager.persistAndFlush(task);
    }
    @Test
    void shouldSaveGoal(){
        Goal g = goalsRepository.save(createGoal("Build the kasuku app",Instant.now(), Instant.now().plus(30, ChronoUnit.DAYS),null, Priority.HIGH, user));

        assertNotNull(g.getId());
    }
    @Test
    void shouldFindOwnersGoalsAndTaskCounts() {
        List<TaskCountByGoal> result = goalsRepository.findAllTaskCounts("kelvin@nyuki.com",  Instant.now());
        List<TaskCountByGoal> dto =  result.stream().filter(d-> d.goalTitle().equals("Run 10km")).toList();
        assertEquals(4, result.size());
        assertEquals(1, dto.getFirst().totalTasks() );
    }

    @Test
    void shouldCountTotalActiveCompletedOverDueGoals() {
        Instant now = Instant.now();

        GoalCountDto result = goalsRepository.findTotalActiveCompletedOverDueGoals(user.getEmail(), now).get();
        assertEquals(4, result.totalGoals());
        assertEquals(2,result.activeGoals());
        assertEquals(0,result.completedGoals());
        assertEquals(1, result.overdueGoals());
    }

    @Test
    void shouldFindActiveAndOverdueGoals() {
        Instant now = Instant.now();
        List<GoalSummaryDto> result = goalsRepository.findActiveAndOverdueGoals(user.getEmail(), now);

        assertEquals(4, result.size());
        assertEquals(2, result.stream().filter(g-> g.status() == ProgressStatus.ACTIVE).toList().size());
        List<GoalSummaryDto> dto = result.stream().filter(g-> g.endDate().isBefore(now)).toList();
        assertEquals("Overdue Goal", dto.getFirst().title());
    }

    @Test
    void shouldSearchByOwner_IgnoringCase() {
        Instant now = Instant.now();
        Page<Goal> result = goalsRepository.searchByOwner(user.getEmail(), "run", pageable);

        assertEquals(2, result.getTotalElements());
    }
}