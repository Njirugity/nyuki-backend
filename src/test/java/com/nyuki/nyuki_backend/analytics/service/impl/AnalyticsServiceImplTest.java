package com.nyuki.nyuki_backend.analytics.service.impl;

import com.nyuki.nyuki_backend.analytics.dto.*;
import com.nyuki.nyuki_backend.common.enums.Priority;
import com.nyuki.nyuki_backend.common.enums.ProgressStatus;
import com.nyuki.nyuki_backend.goals.repository.GoalsRepository;
import com.nyuki.nyuki_backend.schedule.repository.ScheduleRepository;
import com.nyuki.nyuki_backend.tasks.repository.TasksRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceImplTest {

    private static final String EMAIL = "kelvin@nyuki.com";

    @Mock
    private GoalsRepository goalsRepository;
    @Mock
    private TasksRepository tasksRepository;
    @Mock
    private ScheduleRepository scheduleRepository;
    @InjectMocks
    private AnalyticsServiceImpl analyticsService;

    private TaskSummaryDto taskDue(String title, Instant dueDate){
        return new TaskSummaryDto(UUID.randomUUID(), title, dueDate, ProgressStatus.ACTIVE, null);
    }

    private GoalSummaryDto goalEnding(String title, Instant endDate){
        return new GoalSummaryDto(UUID.randomUUID(), title, endDate, ProgressStatus.ACTIVE, Priority.LOW);
    }

    @Test
    void getActiveAndOverdueTasks_SplitsOnDueDate() {
        Instant now = Instant.now();
        TaskSummaryDto overdue = taskDue("Overdue", now.minus(1, ChronoUnit.HOURS));
        TaskSummaryDto active = taskDue("Active", now.plus(1, ChronoUnit.HOURS));
        TaskSummaryDto noDueDate = taskDue("Open-ended", null);
        TaskSummaryDto dueExactlyNow = taskDue("Due now", now);
        when(tasksRepository.findActiveAndOverdueTask(EMAIL, now))
                .thenReturn(List.of(overdue, active, noDueDate, dueExactlyNow));

        ActiveAndOverdueTasksDto result = analyticsService.getActiveAndOverdueTasks(EMAIL, now);

        assertEquals(List.of(overdue), result.overdueTasks());
        assertEquals(List.of(active, noDueDate, dueExactlyNow), result.activeTasks());
    }

    @Test
    void getActiveAndOverdueGoals_SplitsOnEndDate() {
        GoalSummaryDto overdue = goalEnding("Overdue", Instant.now().minus(1, ChronoUnit.DAYS));
        GoalSummaryDto active = goalEnding("Active", Instant.now().plus(1, ChronoUnit.DAYS));
        GoalSummaryDto noEndDate = goalEnding("Open-ended", null);
        when(goalsRepository.findActiveAndOverdueGoals(eq(EMAIL), any(Instant.class)))
                .thenReturn(List.of(overdue, active, noEndDate));

        ActiveAndOverdueGoalsDto result = analyticsService.getActiveAndOverdueGoals(EMAIL);

        assertEquals(List.of(overdue), result.overDueGoals());
        assertEquals(List.of(active, noEndDate), result.activeGoals());
    }

    @Test
    void getGoalsCount_DefaultsToZeros() {
        Instant now = Instant.now();
        when(goalsRepository.findTotalActiveCompletedOverDueGoals(EMAIL, now)).thenReturn(Optional.empty());

        assertEquals(new GoalCountDto(0, 0, 0, 0), analyticsService.getGoalsCount(EMAIL, now));
    }

    @Test
    void getTaskCount_ReturnsRepositoryValue() {
        Instant now = Instant.now();
        TaskCountDto counts = new TaskCountDto(5, 2, 1, 1);
        when(tasksRepository.countAllCompletedActiveOverDueTasks(EMAIL, now)).thenReturn(Optional.of(counts));

        assertEquals(counts, analyticsService.getTaskCount(EMAIL, now));
    }

    @Test
    void getTaskCount_DefaultsToZeros() {
        Instant now = Instant.now();
        when(tasksRepository.countAllCompletedActiveOverDueTasks(EMAIL, now)).thenReturn(Optional.empty());

        assertEquals(new TaskCountDto(0, 0, 0, 0), analyticsService.getTaskCount(EMAIL, now));
    }

    @Test
    void getDashboardResponse_UsesOneHourScheduleWindowAndSameNow() {
        UpcomingScheduleDto upcoming = new UpcomingScheduleDto(UUID.randomUUID(), Instant.now(), "Run", "Fitness");
        when(tasksRepository.findActiveAndOverdueTask(eq(EMAIL), any())).thenReturn(List.of());
        when(goalsRepository.findTotalActiveCompletedOverDueGoals(eq(EMAIL), any())).thenReturn(Optional.empty());
        when(tasksRepository.countAllCompletedActiveOverDueTasks(eq(EMAIL), any())).thenReturn(Optional.empty());
        when(scheduleRepository.findUpcomingSchedulesWithinWindow(eq(EMAIL), any(), any())).thenReturn(List.of(upcoming));

        DashboardResponseDto result = analyticsService.getDashboardResponse(EMAIL);

        ArgumentCaptor<Instant> nowCaptor = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> windowCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(scheduleRepository).findUpcomingSchedulesWithinWindow(eq(EMAIL), nowCaptor.capture(), windowCaptor.capture());
        assertEquals(Duration.ofHours(1), Duration.between(nowCaptor.getValue(), windowCaptor.getValue()));
        verify(tasksRepository).findActiveAndOverdueTask(EMAIL, nowCaptor.getValue());
        verify(goalsRepository).findTotalActiveCompletedOverDueGoals(EMAIL, nowCaptor.getValue());

        assertEquals(List.of(upcoming), result.upcomingScheduleDto());
        assertEquals(new GoalCountDto(0, 0, 0, 0), result.goalCountDto());
        assertEquals(new TaskCountDto(0, 0, 0, 0), result.taskCountDto());
        assertTrue(result.activeAndOverdueTasksDto().activeTasks().isEmpty());
    }

    @Test
    void upcomingSchedule_RemainingMinutes() {
        Instant now = Instant.parse("2026-10-01T08:00:00Z");
        UpcomingScheduleDto dto = new UpcomingScheduleDto(UUID.randomUUID(), now.plus(45, ChronoUnit.MINUTES), "Run", null);

        assertEquals(45, dto.getRemainingMinutes(now));
    }
}
