package com.nyuki.nyuki_backend.strategies.service.impl;

import com.nyuki.nyuki_backend.common.exceptions.GoalNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.StrategyNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.UserNotFoundException;
import com.nyuki.nyuki_backend.goals.entity.Goal;
import com.nyuki.nyuki_backend.goals.repository.GoalsRepository;
import com.nyuki.nyuki_backend.strategies.dto.CreateStrategyDto;
import com.nyuki.nyuki_backend.strategies.dto.StrategyResponseDto;
import com.nyuki.nyuki_backend.strategies.dto.UpdateStrategyDto;
import com.nyuki.nyuki_backend.strategies.entity.Strategy;
import com.nyuki.nyuki_backend.strategies.mapper.StrategiesMapper;
import com.nyuki.nyuki_backend.strategies.mapper.StrategiesMapperImpl;
import com.nyuki.nyuki_backend.strategies.repository.StrategiesRepository;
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

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StrategiesServiceImplTest {

    private static final String EMAIL = "kelvin@nyuki.com";

    @Mock
    private StrategiesRepository strategiesRepository;
    @Spy
    private StrategiesMapper strategiesMapper = new StrategiesMapperImpl();
    @Mock
    private GoalsRepository goalsRepository;
    @Mock
    private TasksRepository tasksRepository;
    @Mock
    private UsersRepository usersRepository;
    @InjectMocks
    private StrategiesServiceImpl strategiesService;

    private Goal goal(String title){
        Goal g = new Goal();
        g.setId(UUID.randomUUID());
        g.setTitle(title);
        return g;
    }

    private Strategy strategy(Goal goal){
        Strategy s = new Strategy();
        s.setId(UUID.randomUUID());
        s.setTitle("Build endurance");
        s.setGoal(goal);
        return s;
    }

    @Test
    void create_LinksGoalAndOwner() {
        Users owner = new Users();
        owner.setEmail(EMAIL);
        Goal goal = goal("Run 10km");
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(goalsRepository.findByIdAndOwnerEmail(goal.getId(), EMAIL)).thenReturn(Optional.of(goal));

        StrategyResponseDto result = strategiesService.create(
                new CreateStrategyDto("Build endurance", "Run 3x a week", goal.getId()), EMAIL);

        ArgumentCaptor<Strategy> captor = ArgumentCaptor.forClass(Strategy.class);
        verify(strategiesRepository).save(captor.capture());
        assertSame(owner, captor.getValue().getOwner());
        assertSame(goal, captor.getValue().getGoal());
        assertEquals("Build endurance", result.title());
        assertEquals(goal.getId(), result.goalId());
        assertEquals("Run 10km", result.goalTitle());
    }

    @Test
    void create_ThrowsWhenGoalNotOwned() {
        UUID goalId = UUID.randomUUID();
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(new Users()));
        when(goalsRepository.findByIdAndOwnerEmail(goalId, EMAIL)).thenReturn(Optional.empty());

        assertThrows(GoalNotFoundException.class,
                () -> strategiesService.create(new CreateStrategyDto("Build endurance", null, goalId), EMAIL));
        verify(strategiesRepository, never()).save(any());
    }

    @Test
    void create_ThrowsWhenUserNotFound() {
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class,
                () -> strategiesService.create(new CreateStrategyDto("Build endurance", null, UUID.randomUUID()), EMAIL));
    }

    @Test
    void getStrategy_ThrowsWhenNotOwned() {
        UUID id = UUID.randomUUID();
        when(strategiesRepository.findByIdAndOwnerEmail(id, EMAIL)).thenReturn(Optional.empty());

        assertThrows(StrategyNotFoundException.class, () -> strategiesService.getStrategy(id, EMAIL));
    }

    @Test
    void getStrategies_MapsPage() {
        Pageable pageable = PageRequest.of(0, 10);
        Strategy s = strategy(goal("Run 10km"));
        when(strategiesRepository.searchByOwner(EMAIL, null, null, pageable))
                .thenReturn(new PageImpl<>(List.of(s), pageable, 1));

        Page<StrategyResponseDto> result = strategiesService.getStrategies(EMAIL, null, null, pageable);

        assertEquals(s.getId(), result.getContent().get(0).id());
    }

    @Test
    void update_TitleOnly_DoesNotTouchTasks() {
        Goal goal = goal("Run 10km");
        Strategy s = strategy(goal);
        when(strategiesRepository.findByIdAndOwnerEmail(s.getId(), EMAIL)).thenReturn(Optional.of(s));

        StrategyResponseDto result = strategiesService.update(s.getId(), new UpdateStrategyDto("Sprint drills", null, null), EMAIL);

        assertEquals("Sprint drills", result.title());
        assertSame(goal, s.getGoal());
        verifyNoInteractions(tasksRepository, goalsRepository);
    }

    @Test
    void update_SameGoal_DoesNotCascade() {
        Goal goal = goal("Run 10km");
        Strategy s = strategy(goal);
        when(strategiesRepository.findByIdAndOwnerEmail(s.getId(), EMAIL)).thenReturn(Optional.of(s));

        strategiesService.update(s.getId(), new UpdateStrategyDto(null, null, goal.getId()), EMAIL);

        verifyNoInteractions(tasksRepository, goalsRepository);
    }

    @Test
    void update_NewGoal_MovesStrategyAndItsTasks() {
        Strategy s = strategy(goal("Run 10km"));
        Goal newGoal = goal("Run a marathon");
        when(strategiesRepository.findByIdAndOwnerEmail(s.getId(), EMAIL)).thenReturn(Optional.of(s));
        when(goalsRepository.findByIdAndOwnerEmail(newGoal.getId(), EMAIL)).thenReturn(Optional.of(newGoal));

        StrategyResponseDto result = strategiesService.update(s.getId(), new UpdateStrategyDto(null, null, newGoal.getId()), EMAIL);

        assertSame(newGoal, s.getGoal());
        assertEquals(newGoal.getId(), result.goalId());
        verify(tasksRepository).updateGoalForStrategy(s, newGoal);
        verify(strategiesRepository).save(s);
    }

    @Test
    void update_NewGoalNotOwned_Throws() {
        Strategy s = strategy(goal("Run 10km"));
        UUID foreignGoal = UUID.randomUUID();
        when(strategiesRepository.findByIdAndOwnerEmail(s.getId(), EMAIL)).thenReturn(Optional.of(s));
        when(goalsRepository.findByIdAndOwnerEmail(foreignGoal, EMAIL)).thenReturn(Optional.empty());

        assertThrows(GoalNotFoundException.class,
                () -> strategiesService.update(s.getId(), new UpdateStrategyDto(null, null, foreignGoal), EMAIL));
        verifyNoInteractions(tasksRepository);
    }

    @Test
    void delete_DeletesOwnedStrategy() {
        Strategy s = strategy(goal("Run 10km"));
        when(strategiesRepository.findByIdAndOwnerEmail(s.getId(), EMAIL)).thenReturn(Optional.of(s));

        strategiesService.delete(s.getId(), EMAIL);

        verify(strategiesRepository).delete(s);
    }

    @Test
    void delete_ThrowsWhenNotOwned() {
        UUID id = UUID.randomUUID();
        when(strategiesRepository.findByIdAndOwnerEmail(id, EMAIL)).thenReturn(Optional.empty());

        assertThrows(StrategyNotFoundException.class, () -> strategiesService.delete(id, EMAIL));
    }
}
