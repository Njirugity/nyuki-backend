package com.nyuki.nyuki_backend.tasks.repository;

import com.nyuki.nyuki_backend.NyukiBackendApplication;
import com.nyuki.nyuki_backend.analytics.dto.TaskCountDto;
import com.nyuki.nyuki_backend.analytics.dto.TaskSummaryDto;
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
class TasksRepositoryTest {
    @Autowired
    private TasksRepository tasksRepository;
    @Autowired
    private TestEntityManager testEntityManager;

    private Users user;
    private Users user2;
    private Goal goal;
    private Goal goal2;
    private Strategy strategy;

    private Pageable pageable = PageRequest.of(0, 10);

    @BeforeEach
    void setUp(){
        Instant now = Instant.now();
        Users user = createUser("Kelvin", "kelvin@nyuki.com", "demo123#");
        Users user2 = createUser("Njeri", "njeri@nyuki.com", "Password12!");
        this.user = testEntityManager.persistAndFlush(user);
        this.user2 = testEntityManager.persist(user2);

        Goal goal = createGoal("Improve mental health", now, now.plus(30, ChronoUnit.DAYS), ProgressStatus.ACTIVE, Priority.MEDIUM, this.user);
        Goal goal2 = createGoal("Run 10km", now, now.plus(30, ChronoUnit.DAYS), ProgressStatus.ACTIVE, Priority.LOW, this.user);
        this.goal = testEntityManager.persistAndFlush(goal);
        this.goal2 = testEntityManager.persistAndFlush(goal2);

        Strategy strategy = createStrategy("Build endurance", user, this.goal2);
        this.strategy = testEntityManager.persistAndFlush(strategy);

        createTask("Meditate in the morning", now.minus(2, ChronoUnit.DAYS), now.plus(3, ChronoUnit.DAYS), ProgressStatus.ACTIVE, Priority.MEDIUM, this.user, this.goal, null);
        createTask("Slow 2km evening run", now, now.plus(2, ChronoUnit.DAYS), ProgressStatus.COMPLETED, Priority.HIGH, this.user, this.goal2, this.strategy);
        createTask("Hit the gym for cardio exercise", now, now.plus(1, ChronoUnit.DAYS), ProgressStatus.NOT_STARTED, Priority.MEDIUM, this.user, this.goal2, null);
        createTask("Research on running shoes", now, now.plus(1, ChronoUnit.DAYS), ProgressStatus.ACTIVE, Priority.LOW, this.user, this.goal2, null);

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
    void updateGoalForStrategy() {
        tasksRepository.updateGoalForStrategy(strategy, goal);
        testEntityManager.flush();
        testEntityManager.clear();

        Page<Task> moved = tasksRepository.searchByOwner("kelvin@nyuki.com", null, goal.getId(), null, null, pageable);
        assertEquals(2, moved.getTotalElements());
        assertTrue(moved.getContent().stream().anyMatch(t -> t.getTitle().equals("Slow 2km evening run")));

        Page<Task> remaining = tasksRepository.searchByOwner("kelvin@nyuki.com", null, goal2.getId(), null, null, pageable);
        assertEquals(2, remaining.getTotalElements());
    }

    @Test
    void shouldSearchTitleCaseInsensitively() {
        Page<Task> result = tasksRepository.searchByOwner("kelvin@nyuki.com", "run", null, null, null, pageable);
        assertEquals(2, result.getTotalElements());
    }
    @Test
    void shouldOrderByPriorityThenDueDate() {
        List<String> titles = tasksRepository.searchByOwner("kelvin@nyuki.com", null, null, null, null, pageable)
                .getContent().stream().map(Task::getTitle).toList();
        assertEquals(List.of(
                "Slow 2km evening run", "Hit the gym for cardio exercise", "Meditate in the morning", "Research on running shoes"
        ), titles);
    }

    @Test
    void shouldFindByOwnerEmail() {
        Page<Task> result = tasksRepository.searchByOwner("kelvin@nyuki.com", null, null, null, null, pageable );
        assertEquals(4, result.getTotalElements());
        List<Task> dto = result.getContent();
        assertTrue(result.getContent().stream().allMatch(t-> t.getOwner().getEmail().equals("kelvin@nyuki.com")));

    }
    @Test
    void shouldFindByOwnerEmailAndGoal(){
        Page<Task> result = tasksRepository.searchByOwner("kelvin@nyuki.com", null, goal.getId(), null, null, pageable );
        assertEquals(1, result.getTotalElements());
        Task task = result.getContent().get(0);
        assertEquals("Meditate in the morning", task.getTitle());
        assertEquals("Improve mental health", task.getGoal().getTitle());
    }

    @Test
    void shouldFindByOwnerEmailAndGoalAndStrategy(){
        Page<Task> result = tasksRepository.searchByOwner("kelvin@nyuki.com", null, goal2.getId(), strategy.getId(), null, pageable );
        assertEquals(1, result.getTotalElements());
        Task task = result.getContent().get(0);
        assertEquals("Slow 2km evening run", task.getTitle());
        assertEquals("Build endurance", task.getStrategy().getTitle());
    }
    @Test
    void shouldFindByOwnerEmailAndStatus(){
        Page<Task> result = tasksRepository.searchByOwner("kelvin@nyuki.com", null, null, null, ProgressStatus.ACTIVE, pageable );
        assertEquals(2, result.getTotalElements());
    }

    @Test
    void findActiveAndOverdueTask_excludesCompletedTasks() {
        Instant now = Instant.now();
        createTask("Overdue task", now.minus(2, ChronoUnit.DAYS), now.minus(1, ChronoUnit.DAYS), ProgressStatus.NOT_STARTED, Priority.HIGH, user, null, null);

        List<TaskSummaryDto> result = tasksRepository.findActiveAndOverdueTask("kelvin@nyuki.com", now);

        List<TaskSummaryDto> overdue = result.stream().filter(t -> t.dueDate().isBefore(now)).toList();

        assertEquals(4, result.size());
        assertEquals(2, result.stream().filter(t->t.status() == ProgressStatus.ACTIVE).toList().size());
        assertEquals(1, overdue.size());
        assertEquals("Overdue task", overdue.getFirst().title());
        assertTrue(result.stream().noneMatch(t -> t.status() == ProgressStatus.COMPLETED));

    }
    @Test
    void countAllCompletedActiveOverDueTasks() {
        Instant now =  Instant.now();
        createTask("Overdue task", now.minus(2, ChronoUnit.DAYS), now.minus(1, ChronoUnit.DAYS), ProgressStatus.NOT_STARTED, Priority.HIGH, user, null, null);
        testEntityManager.clear();
        TaskCountDto counts = tasksRepository
                .countAllCompletedActiveOverDueTasks("kelvin@nyuki.com", Instant.now().plus(3, ChronoUnit.HOURS))
                .orElseThrow();
        assertEquals(5, counts.totalTasks());
        assertEquals(1, counts.completedTasks());
        assertEquals(2, counts.activeTasks());

        assertEquals(1, counts.overDueTasks());
    }
    @Test
    void countAllCompletedActiveOverDueTasks_forUserWithoutTasks() {
        Users empty = testEntityManager.persistAndFlush(createUser("Amina", "amina@nyuki.com", "Password12!"));
        TaskCountDto counts = tasksRepository.countAllCompletedActiveOverDueTasks(empty.getEmail(), Instant.now()).orElseThrow();
        assertEquals(0, counts.totalTasks());
        assertEquals(0, counts.overDueTasks());
    }

}