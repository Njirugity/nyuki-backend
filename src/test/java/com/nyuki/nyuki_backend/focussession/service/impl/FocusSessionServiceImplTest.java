package com.nyuki.nyuki_backend.focussession.service.impl;

import com.nyuki.nyuki_backend.common.enums.ProgressStatus;
import com.nyuki.nyuki_backend.common.exceptions.FocusSessionNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.InvalidRequestException;
import com.nyuki.nyuki_backend.common.exceptions.ScheduleNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.UserNotFoundException;
import com.nyuki.nyuki_backend.focussession.dto.CreateFocusSessionDto;
import com.nyuki.nyuki_backend.focussession.dto.FocusSessionResponseDto;
import com.nyuki.nyuki_backend.focussession.dto.UpdateFocusSessionDto;
import com.nyuki.nyuki_backend.focussession.entity.FocusSession;
import com.nyuki.nyuki_backend.focussession.mapper.FocusSessionMapper;
import com.nyuki.nyuki_backend.focussession.mapper.FocusSessionMapperImpl;
import com.nyuki.nyuki_backend.focussession.repository.FocusSessionRepository;
import com.nyuki.nyuki_backend.schedule.entity.Schedule;
import com.nyuki.nyuki_backend.schedule.repository.ScheduleRepository;
import com.nyuki.nyuki_backend.tasks.entity.Task;
import com.nyuki.nyuki_backend.users.entity.Users;
import com.nyuki.nyuki_backend.users.repository.UsersRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FocusSessionServiceImplTest {

    private static final String EMAIL = "kelvin@nyuki.com";

    @Mock
    private FocusSessionRepository focusSessionRepository;
    @Spy
    private FocusSessionMapper focusSessionMapper = new FocusSessionMapperImpl();
    @Mock
    private ScheduleRepository scheduleRepository;
    @Mock
    private UsersRepository usersRepository;
    @InjectMocks
    private FocusSessionServiceImpl focusSessionService;

    private Schedule schedule(){
        Task task = new Task();
        task.setId(UUID.randomUUID());
        Schedule s = new Schedule();
        s.setId(UUID.randomUUID());
        s.setTask(task);
        return s;
    }

    private FocusSession session(ProgressStatus status, Instant startedAt){
        FocusSession f = new FocusSession();
        f.setId(UUID.randomUUID());
        f.setStatus(status);
        f.setStartedAt(startedAt);
        f.setPausedSeconds(0L);
        return f;
    }

    private FocusSession owned(FocusSession f){
        when(focusSessionRepository.findByIdAndOwnerEmail(f.getId(), EMAIL)).thenReturn(Optional.of(f));
        return f;
    }

    private void givenOwnerAndSchedule(Schedule s){
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(new Users()));
        when(scheduleRepository.findByIdAndOwnerEmail(s.getId(), EMAIL)).thenReturn(Optional.of(s));
    }

    // ---- create ----

    @Test
    void create_WithoutTimes_StartsActiveSessionNow() {
        Schedule s = schedule();
        givenOwnerAndSchedule(s);
        Instant before = Instant.now();

        FocusSessionResponseDto result = focusSessionService.create(new CreateFocusSessionDto(s.getId(), null, null), EMAIL);

        assertEquals(ProgressStatus.ACTIVE, result.status());
        assertFalse(result.startedAt().isBefore(before));
        assertNull(result.endedAt());
        assertNull(result.duration());
        assertEquals(0L, result.pausedSeconds());
        assertEquals(s.getId(), result.scheduleId());
        assertEquals(s.getTask().getId(), result.taskId());
        verify(focusSessionRepository).save(any(FocusSession.class));
    }

    @Test
    void create_WithEndTime_IsCompletedWithDuration() {
        Schedule s = schedule();
        givenOwnerAndSchedule(s);
        Instant start = Instant.parse("2026-10-01T08:00:00Z");
        Instant end = start.plus(25, ChronoUnit.MINUTES);

        FocusSessionResponseDto result = focusSessionService.create(new CreateFocusSessionDto(s.getId(), start, end), EMAIL);

        assertEquals(ProgressStatus.COMPLETED, result.status());
        assertEquals(25 * 60L, result.duration());
    }

    @Test
    void create_EndNotAfterStart_Throws() {
        Schedule s = schedule();
        givenOwnerAndSchedule(s);
        Instant start = Instant.parse("2026-10-01T08:00:00Z");

        InvalidRequestException e = assertThrows(InvalidRequestException.class,
                () -> focusSessionService.create(new CreateFocusSessionDto(s.getId(), start, start), EMAIL));
        assertEquals("End time must be after start time", e.getMessage());
        verify(focusSessionRepository, never()).save(any());
    }

    @Test
    void create_ScheduleNotOwned_Throws() {
        UUID scheduleId = UUID.randomUUID();
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(new Users()));
        when(scheduleRepository.findByIdAndOwnerEmail(scheduleId, EMAIL)).thenReturn(Optional.empty());

        assertThrows(ScheduleNotFoundException.class,
                () -> focusSessionService.create(new CreateFocusSessionDto(scheduleId, null, null), EMAIL));
    }

    @Test
    void create_UserNotFound_Throws() {
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class,
                () -> focusSessionService.create(new CreateFocusSessionDto(UUID.randomUUID(), null, null), EMAIL));
    }

    // ---- pause / resume / stop ----

    @Test
    void pause_ActiveSession_BecomesPaused() {
        FocusSession f = owned(session(ProgressStatus.ACTIVE, Instant.now().minus(10, ChronoUnit.MINUTES)));

        FocusSessionResponseDto result = focusSessionService.pause(f.getId(), EMAIL);

        assertEquals(ProgressStatus.PAUSED, result.status());
        assertNotNull(result.pausedAt());
        verify(focusSessionRepository).save(f);
    }

    @Test
    void pause_NonActiveSession_Throws() {
        FocusSession f = owned(session(ProgressStatus.PAUSED, Instant.now()));

        InvalidRequestException e = assertThrows(InvalidRequestException.class, () -> focusSessionService.pause(f.getId(), EMAIL));
        assertEquals("Only an active session can be paused", e.getMessage());
    }

    @Test
    void resume_PausedSession_AccumulatesPausedSeconds() {
        FocusSession f = session(ProgressStatus.PAUSED, Instant.now().minus(10, ChronoUnit.MINUTES));
        f.setPausedSeconds(30L);
        f.setPausedAt(Instant.now().minus(2, ChronoUnit.MINUTES));
        owned(f);

        FocusSessionResponseDto result = focusSessionService.resume(f.getId(), EMAIL);

        assertEquals(ProgressStatus.ACTIVE, result.status());
        assertNull(result.pausedAt());
        // 30s already paused + ~120s from this pause
        assertTrue(result.pausedSeconds() >= 150 && result.pausedSeconds() <= 152, "was " + result.pausedSeconds());
    }

    @Test
    void resume_NonPausedSession_Throws() {
        FocusSession f = owned(session(ProgressStatus.ACTIVE, Instant.now()));

        assertThrows(InvalidRequestException.class, () -> focusSessionService.resume(f.getId(), EMAIL));
    }

    @Test
    void stop_ActiveSession_CompletesWithDurationExcludingPauses() {
        FocusSession f = session(ProgressStatus.ACTIVE, Instant.now().minus(10, ChronoUnit.MINUTES));
        f.setPausedSeconds(100L);
        owned(f);

        FocusSessionResponseDto result = focusSessionService.stop(f.getId(), EMAIL);

        assertEquals(ProgressStatus.COMPLETED, result.status());
        assertNotNull(result.endedAt());
        assertTrue(result.duration() >= 499 && result.duration() <= 501, "was " + result.duration());
    }

    @Test
    void stop_PausedSession_ClosesOpenPause() {
        FocusSession f = session(ProgressStatus.PAUSED, Instant.now().minus(10, ChronoUnit.MINUTES));
        f.setPausedAt(Instant.now().minus(4, ChronoUnit.MINUTES));
        owned(f);

        FocusSessionResponseDto result = focusSessionService.stop(f.getId(), EMAIL);

        assertNull(result.pausedAt());
        assertTrue(result.pausedSeconds() >= 240 && result.pausedSeconds() <= 241, "was " + result.pausedSeconds());
        assertTrue(result.duration() >= 359 && result.duration() <= 361, "was " + result.duration());
    }

    @Test
    void stop_CompletedSession_Throws() {
        FocusSession f = owned(session(ProgressStatus.COMPLETED, Instant.now().minus(10, ChronoUnit.MINUTES)));

        InvalidRequestException e = assertThrows(InvalidRequestException.class, () -> focusSessionService.stop(f.getId(), EMAIL));
        assertEquals("Only an active or paused session can be stopped", e.getMessage());
    }

    // ---- update ----

    @Test
    void update_StatusOtherThanCancelled_Throws() {
        FocusSession f = owned(session(ProgressStatus.ACTIVE, Instant.now()));

        assertThrows(InvalidRequestException.class,
                () -> focusSessionService.update(f.getId(), new UpdateFocusSessionDto(null, null, ProgressStatus.COMPLETED), EMAIL));
        verify(focusSessionRepository, never()).save(any());
    }

    @Test
    void update_EndedAtOnRunningSession_Throws() {
        FocusSession f = owned(session(ProgressStatus.ACTIVE, Instant.now().minus(5, ChronoUnit.MINUTES)));

        InvalidRequestException e = assertThrows(InvalidRequestException.class,
                () -> focusSessionService.update(f.getId(), new UpdateFocusSessionDto(null, Instant.now(), null), EMAIL));
        assertEquals("Use stop to end a running session", e.getMessage());
    }

    @Test
    void update_CancelPausedSession_EndsAndClosesPause() {
        FocusSession f = session(ProgressStatus.PAUSED, Instant.now().minus(10, ChronoUnit.MINUTES));
        f.setPausedAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        owned(f);

        FocusSessionResponseDto result = focusSessionService.update(
                f.getId(), new UpdateFocusSessionDto(null, null, ProgressStatus.CANCELLED), EMAIL);

        assertEquals(ProgressStatus.CANCELLED, result.status());
        assertNotNull(result.endedAt());
        assertNull(result.pausedAt());
        assertTrue(result.pausedSeconds() >= 60);
        assertNotNull(result.duration());
    }

    @Test
    void update_CompletedSessionStartTime_RecomputesDuration() {
        Instant start = Instant.parse("2026-10-01T08:00:00Z");
        FocusSession f = session(ProgressStatus.COMPLETED, start);
        f.setEndedAt(start.plus(30, ChronoUnit.MINUTES));
        f.setDuration(30 * 60L);
        owned(f);

        FocusSessionResponseDto result = focusSessionService.update(
                f.getId(), new UpdateFocusSessionDto(start.plus(10, ChronoUnit.MINUTES), null, null), EMAIL);

        assertEquals(20 * 60L, result.duration());
    }

    @Test
    void update_PausedTimeExceedingSessionLength_Throws() {
        Instant start = Instant.parse("2026-10-01T08:00:00Z");
        FocusSession f = session(ProgressStatus.COMPLETED, start);
        f.setEndedAt(start.plus(30, ChronoUnit.MINUTES));
        f.setPausedSeconds(20 * 60L);
        owned(f);

        InvalidRequestException e = assertThrows(InvalidRequestException.class, () -> focusSessionService.update(
                f.getId(), new UpdateFocusSessionDto(start.plus(15, ChronoUnit.MINUTES), null, null), EMAIL));
        assertEquals("Paused time cannot exceed the session length", e.getMessage());
    }

    // ---- lookup / delete ----

    @Test
    void getFocusSession_NotOwned_Throws() {
        UUID id = UUID.randomUUID();
        when(focusSessionRepository.findByIdAndOwnerEmail(id, EMAIL)).thenReturn(Optional.empty());

        assertThrows(FocusSessionNotFoundException.class, () -> focusSessionService.getFocusSession(id, EMAIL));
    }

    @Test
    void delete_DeletesOwnedSession() {
        FocusSession f = owned(session(ProgressStatus.COMPLETED, Instant.now()));

        focusSessionService.delete(f.getId(), EMAIL);

        verify(focusSessionRepository).delete(f);
    }
}
