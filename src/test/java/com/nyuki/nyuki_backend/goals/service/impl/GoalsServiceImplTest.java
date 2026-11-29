package com.nyuki.nyuki_backend.goals.service.impl;

import com.nyuki.nyuki_backend.common.enums.Priority;
import com.nyuki.nyuki_backend.common.enums.ProgressStatus;
import com.nyuki.nyuki_backend.common.exceptions.GoalNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.InvalidRequestException;
import com.nyuki.nyuki_backend.common.exceptions.UserNotFoundException;
import com.nyuki.nyuki_backend.goals.dto.CreateGoalDto;
import com.nyuki.nyuki_backend.goals.dto.GoalResponseDto;
import com.nyuki.nyuki_backend.goals.dto.UpdateGoalDto;
import com.nyuki.nyuki_backend.goals.entity.Goal;
import com.nyuki.nyuki_backend.goals.mapper.GoalsMapper;
import com.nyuki.nyuki_backend.goals.repository.GoalsRepository;
import com.nyuki.nyuki_backend.users.entity.Users;
import com.nyuki.nyuki_backend.users.repository.UsersRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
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
class GoalsServiceImplTest {

    @Mock
    private GoalsRepository goalsRepository;
    @Mock
    private UsersRepository usersRepository;
    @Mock
    private GoalsMapper goalsMapper;
    @InjectMocks
    private GoalsServiceImpl goalsService;

    private Users u1(){
        Users u = new Users();
        u.setUserName("Kelvin");
        u.setEmail("kelvin@nyuki.com");
        u.setPassword("demo123#");
        return u;
    }

    private Goal g1(){
        Goal g = new Goal();
        g.setTitle("Set goal");
        g.setStartDate(Instant.now());
        g.setEndDate(Instant.now().plus(30, ChronoUnit.DAYS));
        g.setPriority(Priority.HIGH);

        return g;
    }
    @Test
    void create_ReturnsGoalResponseDto() {
        Users owner = u1();
        Instant now = Instant.now();
//        CreateGoalDto g = new CreateGoalDto(
//                "Active goal","", now, now.plus(30, ChronoUnit.DAYS), null, Priority.HIGH);
//
        CreateGoalDto g = mock(CreateGoalDto.class);
        Goal goal = g1();
        GoalResponseDto expected = mock(GoalResponseDto.class);

        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(owner));
        when(goalsMapper.toGoal(g)).thenReturn(goal);
        when(goalsMapper.toDto(goal)).thenReturn(expected);

        GoalResponseDto result = goalsService.create(g, "kelvin@nyuki.com");

        assertSame(expected, result);
//        ArgumentCaptor<Goal> captor = ArgumentCaptor.forClass(Goal.class);
//        verify(goalsRepository).save(captor.capture());
//        Goal saved = captor.getValue();
        verify(goalsRepository).save(goal);

        assertEquals(ProgressStatus.NOT_STARTED, goal.getStatus());
        assertSame(owner, goal.getOwner());
    }
    @Test
    void create_ReturnsStatusAsNotStarted(){
        Users owner = u1();
        Instant now = Instant.now();

        CreateGoalDto g = new CreateGoalDto(
                "Active goal","", now, now.plus(30, ChronoUnit.DAYS), null, Priority.HIGH);

        Goal goal = g1();

        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(owner));
        when(goalsMapper.toGoal(g)).thenReturn(goal);

        GoalResponseDto result = goalsService.create(g, owner.getEmail());
        assertEquals(ProgressStatus.NOT_STARTED, goal.getStatus());
    }

    @Test
    void create_ThrowsWhenUserNotFound(){
        CreateGoalDto g = mock(CreateGoalDto.class);
        when(usersRepository.findByEmail("ghost@nyuki.com")).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> goalsService.create(g, "ghost@nyuki.com"));
        verify(goalsRepository, never()).save(any());
    }

    @Test
    void create_KeepsProvidedStatus(){
        CreateGoalDto g = mock(CreateGoalDto.class);
        Goal goal = g1();
        goal.setStatus(ProgressStatus.ACTIVE);
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(u1()));
        when(goalsMapper.toGoal(g)).thenReturn(goal);

        goalsService.create(g, "kelvin@nyuki.com");

        assertEquals(ProgressStatus.ACTIVE, goal.getStatus());
    }

    @Test
    void create_ThrowsWhenEndDateBeforeStartDate(){
        CreateGoalDto g = mock(CreateGoalDto.class);
        Goal goal = g1();
        goal.setEndDate(goal.getStartDate().minus(1, ChronoUnit.DAYS));
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(u1()));
        when(goalsMapper.toGoal(g)).thenReturn(goal);

        InvalidRequestException e = assertThrows(InvalidRequestException.class,
                () -> goalsService.create(g, "kelvin@nyuki.com"));
        assertEquals("End date cannot be before start date", e.getMessage());
        verify(goalsRepository, never()).save(any());
    }

    @Test
    void getGoal_ReturnsOwnedGoal(){
        UUID gId = UUID.randomUUID();
        Goal goal = g1();
        GoalResponseDto expected = mock(GoalResponseDto.class);
        when(goalsRepository.findByIdAndOwnerEmail(gId, "kelvin@nyuki.com")).thenReturn(Optional.of(goal));
        when(goalsMapper.toDto(goal)).thenReturn(expected);

        assertSame(expected, goalsService.getGoal(gId, "kelvin@nyuki.com"));
    }

    @Test
    void getGoal_ThrowsWhenNotOwned(){
        UUID gId = UUID.randomUUID();
        when(goalsRepository.findByIdAndOwnerEmail(gId, "njeri@nyuki.com")).thenReturn(Optional.empty());

        assertThrows(GoalNotFoundException.class, () -> goalsService.getGoal(gId, "njeri@nyuki.com"));
    }

    @Test
    void getGoals_MapsRepositoryPage(){
        Pageable pageable = PageRequest.of(0, 10);
        Goal goal = g1();
        GoalResponseDto dto = mock(GoalResponseDto.class);
        when(goalsRepository.searchByOwner("kelvin@nyuki.com", "run", pageable))
                .thenReturn(new PageImpl<>(List.of(goal), pageable, 1));
        when(goalsMapper.toDto(goal)).thenReturn(dto);

        Page<GoalResponseDto> result = goalsService.getGoals("kelvin@nyuki.com", "run", pageable);

        assertEquals(1, result.getTotalElements());
        assertSame(dto, result.getContent().get(0));
    }

    @Test
    void update() {
        UUID gId = UUID.randomUUID();
        Goal goal = g1();
        UpdateGoalDto dto = new UpdateGoalDto("New title", null, null, null, ProgressStatus.ACTIVE, null);
        GoalResponseDto expected = mock(GoalResponseDto.class);
        when(goalsRepository.findByIdAndOwnerEmail(gId, "kelvin@nyuki.com")).thenReturn(Optional.of(goal));
        when(goalsMapper.toDto(goal)).thenReturn(expected);

        GoalResponseDto result = goalsService.update(gId, dto, "kelvin@nyuki.com");

        assertSame(expected, result);
        verify(goalsMapper).updateGoal(dto, goal);
        verify(goalsRepository).save(goal);
    }

    @Test
    void update_ThrowsWhenNewEndDateBeforeStartDate() {
        UUID gId = UUID.randomUUID();
        Goal goal = g1();
        Instant badEnd = goal.getStartDate().minus(1, ChronoUnit.DAYS);
        UpdateGoalDto dto = new UpdateGoalDto(null, null, null, badEnd, null, null);
        when(goalsRepository.findByIdAndOwnerEmail(gId, "kelvin@nyuki.com")).thenReturn(Optional.of(goal));
        doAnswer(inv -> { goal.setEndDate(badEnd); return null; }).when(goalsMapper).updateGoal(dto, goal);

        assertThrows(InvalidRequestException.class, () -> goalsService.update(gId, dto, "kelvin@nyuki.com"));
        verify(goalsRepository, never()).save(any());
    }

    @Test
    void update_ThrowsWhenNotOwned() {
        UUID gId = UUID.randomUUID();
        UpdateGoalDto dto = new UpdateGoalDto("New title", null, null, null, null, null);
        when(goalsRepository.findByIdAndOwnerEmail(gId, "njeri@nyuki.com")).thenReturn(Optional.empty());

        assertThrows(GoalNotFoundException.class, () -> goalsService.update(gId, dto, "njeri@nyuki.com"));
        verifyNoInteractions(goalsMapper);
    }

    @Test
    void delete() {
        UUID gId = UUID.randomUUID();
        Goal goal = g1();
        when(goalsRepository.findByIdAndOwnerEmail(gId, "kelvin@nyuki.com")).thenReturn(Optional.of(goal));

        goalsService.delete(gId, "kelvin@nyuki.com");

        verify(goalsRepository).delete(goal);
    }

    @Test
    void delete_ThrowsWhenNotOwned() {
        UUID gId = UUID.randomUUID();
        when(goalsRepository.findByIdAndOwnerEmail(gId, "njeri@nyuki.com")).thenReturn(Optional.empty());

        assertThrows(GoalNotFoundException.class, () -> goalsService.delete(gId, "njeri@nyuki.com"));
        verify(goalsRepository, never()).delete(any());
    }
}