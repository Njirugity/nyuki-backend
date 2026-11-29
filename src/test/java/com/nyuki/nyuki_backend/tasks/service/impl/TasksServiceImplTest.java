package com.nyuki.nyuki_backend.tasks.service.impl;

import com.nyuki.nyuki_backend.common.enums.Priority;
import com.nyuki.nyuki_backend.common.enums.ProgressStatus;
import com.nyuki.nyuki_backend.common.exceptions.GoalNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.InvalidRequestException;
import com.nyuki.nyuki_backend.common.exceptions.StrategyNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.TaskNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.UserNotFoundException;
import com.nyuki.nyuki_backend.goals.entity.Goal;
import com.nyuki.nyuki_backend.goals.repository.GoalsRepository;
import com.nyuki.nyuki_backend.strategies.entity.Strategy;
import com.nyuki.nyuki_backend.strategies.repository.StrategiesRepository;
import com.nyuki.nyuki_backend.tasks.dto.CreateTaskDto;
import com.nyuki.nyuki_backend.tasks.dto.TaskResponseDto;
import com.nyuki.nyuki_backend.tasks.dto.UpdateTaskDto;
import com.nyuki.nyuki_backend.tasks.entity.Task;
import com.nyuki.nyuki_backend.tasks.mapper.TasksMapper;
import com.nyuki.nyuki_backend.tasks.mapper.TasksMapperImpl;
import com.nyuki.nyuki_backend.tasks.repository.TasksRepository;
import com.nyuki.nyuki_backend.users.entity.Users;
import com.nyuki.nyuki_backend.users.repository.UsersRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TasksServiceImplTest {
    @Mock
    private TasksRepository tasksRepository;
    @Spy
    private TasksMapper tasksMapper = new TasksMapperImpl();
    @Mock
    private GoalsRepository goalsRepository;
    @Mock
    private StrategiesRepository strategiesRepository;
    @Mock
    private UsersRepository usersRepository;
    @InjectMocks
    private TasksServiceImpl tasksService;

    private Users owner(){
        Users u = new Users();
        u.setId(UUID.randomUUID());
        u.setUserName("Kelvin");
        u.setEmail("kelvin@nyuki.com");
        return u;
    }

    private Goal goal(String title){
        Goal g = new Goal();
        g.setId(UUID.randomUUID());
        g.setTitle(title);
        return g;
    }

    private Strategy strategy(String title, Goal goal){
        Strategy s = new Strategy();
        s.setId(UUID.randomUUID());
        s.setTitle(title);
        s.setGoal(goal);
        return s;
    }

    private Task task(ProgressStatus status){
        Task t = new Task();
        t.setId(UUID.randomUUID());
        t.setTitle("Morning run");
        t.setStatus(status);
        t.setPriority(Priority.LOW);
        return t;
    }

    private CreateTaskDto createDto(ProgressStatus status, UUID goalId, UUID strategyId){
        Instant now = Instant.now();
        return new CreateTaskDto("Morning run", "5km", now, now.plus(1, ChronoUnit.HOURS),
                status, Priority.LOW, goalId, strategyId);
    }

    private UpdateTaskDto updateDto(ProgressStatus status, UUID goalId, UUID strategyId){
        return new UpdateTaskDto(null, null, null, null, status, null, goalId, strategyId);
    }

    private Task savedTask(){
        ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
        verify(tasksRepository).save(captor.capture());
        return captor.getValue();
    }

    // ---- create ----

    @Test
    void create_DefaultsStatusToNotStartedAndSetsOwner() {
        Users owner = owner();
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(owner));

        TaskResponseDto result = tasksService.create(createDto(null, null, null), "kelvin@nyuki.com");

        Task saved = savedTask();
        assertEquals(ProgressStatus.NOT_STARTED, saved.getStatus());
        assertSame(owner, saved.getOwner());
        assertNull(saved.getCompletedAt());
        assertNull(saved.getGoal());
        assertEquals("Morning run", result.title());
        assertEquals(ProgressStatus.NOT_STARTED, result.status());
    }

    @Test
    void create_CompletedTaskGetsCompletedAt() {
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(owner()));

        TaskResponseDto result = tasksService.create(createDto(ProgressStatus.COMPLETED, null, null), "kelvin@nyuki.com");

        assertNotNull(result.completedAt());
    }

    @Test
    void create_WithGoal_LinksGoal() {
        Goal goal = goal("Run 10km");
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(owner()));
        when(goalsRepository.findByIdAndOwnerEmail(goal.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(goal));

        TaskResponseDto result = tasksService.create(createDto(null, goal.getId(), null), "kelvin@nyuki.com");

        assertEquals(goal.getId(), result.goalId());
        assertNull(result.strategyId());
    }

    @Test
    void create_WithStrategyOnly_InheritsStrategyGoal() {
        Goal goal = goal("Run 10km");
        Strategy strategy = strategy("Build endurance", goal);
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(owner()));
        when(strategiesRepository.findByIdAndOwnerEmail(strategy.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(strategy));

        TaskResponseDto result = tasksService.create(createDto(null, null, strategy.getId()), "kelvin@nyuki.com");

        assertEquals(goal.getId(), result.goalId());
        assertEquals(strategy.getId(), result.strategyId());
    }

    @Test
    void create_ThrowsWhenStrategyBelongsToAnotherGoal() {
        Goal goal = goal("Run 10km");
        Strategy strategy = strategy("Study daily", goal("Pass exams"));
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(owner()));
        when(goalsRepository.findByIdAndOwnerEmail(goal.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(goal));
        when(strategiesRepository.findByIdAndOwnerEmail(strategy.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(strategy));

        InvalidRequestException e = assertThrows(InvalidRequestException.class,
                () -> tasksService.create(createDto(null, goal.getId(), strategy.getId()), "kelvin@nyuki.com"));
        assertEquals("Strategy does not belong to this goal", e.getMessage());
        verify(tasksRepository, never()).save(any());
    }

    @Test
    void create_ThrowsWhenGoalNotOwned() {
        UUID goalId = UUID.randomUUID();
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(owner()));
        when(goalsRepository.findByIdAndOwnerEmail(goalId, "kelvin@nyuki.com")).thenReturn(Optional.empty());

        assertThrows(GoalNotFoundException.class, () -> tasksService.create(createDto(null, goalId, null), "kelvin@nyuki.com"));
    }

    @Test
    void create_ThrowsWhenStrategyNotOwned() {
        UUID strategyId = UUID.randomUUID();
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(owner()));
        when(strategiesRepository.findByIdAndOwnerEmail(strategyId, "kelvin@nyuki.com")).thenReturn(Optional.empty());

        assertThrows(StrategyNotFoundException.class,
                () -> tasksService.create(createDto(null, null, strategyId), "kelvin@nyuki.com"));
    }

    @Test
    void create_ThrowsWhenDueDateBeforeStartDate() {
        Instant now = Instant.now();
        CreateTaskDto dto = new CreateTaskDto("Morning run", null, now, now.minus(1, ChronoUnit.HOURS),
                null, Priority.LOW, null, null);
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(owner()));

        InvalidRequestException e = assertThrows(InvalidRequestException.class, () -> tasksService.create(dto, "kelvin@nyuki.com"));
        assertEquals("Due date cannot be before start date", e.getMessage());
    }

    @Test
    void create_ThrowsWhenUserNotFound() {
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> tasksService.create(createDto(null, null, null), "kelvin@nyuki.com"));
        verifyNoInteractions(tasksRepository);
    }

    // ---- read ----

    @Test
    void getTask_ThrowsWhenNotOwned() {
        UUID id = UUID.randomUUID();
        when(tasksRepository.findByIdAndOwnerEmail(id, "kelvin@nyuki.com")).thenReturn(Optional.empty());

        TaskNotFoundException e = assertThrows(TaskNotFoundException.class, () -> tasksService.getTask(id, "kelvin@nyuki.com"));
        assertEquals("Task not found", e.getMessage());
    }

    @Test
    void getTasks_PassesFiltersAndMapsPage() {
        Pageable pageable = PageRequest.of(0, 5);
        UUID goalId = UUID.randomUUID();
        Task t = task(ProgressStatus.ACTIVE);
        when(tasksRepository.searchByOwner("kelvin@nyuki.com", "run", goalId, null, ProgressStatus.ACTIVE, pageable))
                .thenReturn(new PageImpl<>(List.of(t), pageable, 1));

        Page<TaskResponseDto> result = tasksService.getTasks("kelvin@nyuki.com", "run", goalId, null, ProgressStatus.ACTIVE, pageable);

        assertEquals(1, result.getTotalElements());
        assertEquals(t.getId(), result.getContent().get(0).id());
    }

    // ---- update ----

    @Test
    void update_ToCompleted_SetsCompletedAt() {
        Task t = task(ProgressStatus.ACTIVE);
        when(tasksRepository.findByIdAndOwnerEmail(t.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(t));

        tasksService.update(t.getId(), updateDto(ProgressStatus.COMPLETED, null, null), "kelvin@nyuki.com");

        assertEquals(ProgressStatus.COMPLETED, t.getStatus());
        assertNotNull(t.getCompletedAt());
    }

    @Test
    void update_AlreadyCompleted_KeepsOriginalCompletedAt() {
        Task t = task(ProgressStatus.COMPLETED);
        Instant completedAt = Instant.now().minus(2, ChronoUnit.DAYS);
        t.setCompletedAt(completedAt);
        when(tasksRepository.findByIdAndOwnerEmail(t.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(t));

        tasksService.update(t.getId(), new UpdateTaskDto("Renamed", null, null, null, null, null, null, null), "kelvin@nyuki.com");

        assertEquals("Renamed", t.getTitle());
        assertEquals(completedAt, t.getCompletedAt());
    }

    @Test
    void update_ReopeningTask_ClearsCompletedAt() {
        Task t = task(ProgressStatus.COMPLETED);
        t.setCompletedAt(Instant.now());
        when(tasksRepository.findByIdAndOwnerEmail(t.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(t));

        tasksService.update(t.getId(), updateDto(ProgressStatus.ACTIVE, null, null), "kelvin@nyuki.com");

        assertNull(t.getCompletedAt());
    }

    @Test
    void update_WithoutLinkChanges_KeepsGoalAndStrategy() {
        Goal goal = goal("Run 10km");
        Strategy strategy = strategy("Build endurance", goal);
        Task t = task(ProgressStatus.ACTIVE);
        t.setGoal(goal);
        t.setStrategy(strategy);
        when(tasksRepository.findByIdAndOwnerEmail(t.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(t));

        tasksService.update(t.getId(), updateDto(null, null, null), "kelvin@nyuki.com");

        assertSame(goal, t.getGoal());
        assertSame(strategy, t.getStrategy());
        verifyNoInteractions(goalsRepository, strategiesRepository);
    }

    @Test
    void update_NewStrategy_MovesTaskToStrategyGoal() {
        Goal oldGoal = goal("Run 10km");
        Goal newGoal = goal("Pass exams");
        Strategy newStrategy = strategy("Study daily", newGoal);
        Task t = task(ProgressStatus.ACTIVE);
        t.setGoal(oldGoal);
        when(tasksRepository.findByIdAndOwnerEmail(t.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(t));
        when(strategiesRepository.findByIdAndOwnerEmail(newStrategy.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(newStrategy));

        tasksService.update(t.getId(), updateDto(null, null, newStrategy.getId()), "kelvin@nyuki.com");

        assertSame(newGoal, t.getGoal());
        assertSame(newStrategy, t.getStrategy());
    }

    @Test
    void update_NewGoalConflictingWithExistingStrategy_Throws() {
        Goal goal = goal("Run 10km");
        Goal otherGoal = goal("Pass exams");
        Task t = task(ProgressStatus.ACTIVE);
        t.setGoal(goal);
        t.setStrategy(strategy("Build endurance", goal));
        when(tasksRepository.findByIdAndOwnerEmail(t.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(t));
        when(goalsRepository.findByIdAndOwnerEmail(otherGoal.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(otherGoal));

        assertThrows(InvalidRequestException.class,
                () -> tasksService.update(t.getId(), updateDto(null, otherGoal.getId(), null), "kelvin@nyuki.com"));
        verify(tasksRepository, never()).save(any());
    }

    @Test
    void update_ThrowsWhenNotOwned() {
        UUID id = UUID.randomUUID();
        when(tasksRepository.findByIdAndOwnerEmail(id, "kelvin@nyuki.com")).thenReturn(Optional.empty());

        assertThrows(TaskNotFoundException.class, () -> tasksService.update(id, updateDto(null, null, null), "kelvin@nyuki.com"));
    }

    // ---- delete ----

    @Test
    void delete_DeletesOwnedTask() {
        Task t = task(ProgressStatus.ACTIVE);
        when(tasksRepository.findByIdAndOwnerEmail(t.getId(), "kelvin@nyuki.com")).thenReturn(Optional.of(t));

        tasksService.delete(t.getId(), "kelvin@nyuki.com");

        verify(tasksRepository).delete(t);
    }

    @Test
    void delete_ThrowsWhenNotOwned() {
        UUID id = UUID.randomUUID();
        when(tasksRepository.findByIdAndOwnerEmail(id, "kelvin@nyuki.com")).thenReturn(Optional.empty());

        assertThrows(TaskNotFoundException.class, () -> tasksService.delete(id, "kelvin@nyuki.com"));
        verify(tasksRepository, never()).delete(any());
    }
}
