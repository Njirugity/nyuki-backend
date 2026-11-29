package com.nyuki.nyuki_backend.schedule.service.impl;

import com.nyuki.nyuki_backend.common.exceptions.ScheduleNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.TaskNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.UserNotFoundException;
import com.nyuki.nyuki_backend.schedule.dto.CreateScheduleDto;
import com.nyuki.nyuki_backend.schedule.dto.ScheduleResponseDto;
import com.nyuki.nyuki_backend.schedule.dto.UpdateScheduleDto;
import com.nyuki.nyuki_backend.schedule.entity.Schedule;
import com.nyuki.nyuki_backend.schedule.mapper.ScheduleMapper;
import com.nyuki.nyuki_backend.schedule.mapper.ScheduleMapperImpl;
import com.nyuki.nyuki_backend.schedule.repository.ScheduleRepository;
import com.nyuki.nyuki_backend.tasks.entity.Task;
import com.nyuki.nyuki_backend.tasks.service.TasksService;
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
class ScheduleServiceImplTest {

    private static final String EMAIL = "kelvin@nyuki.com";

    @Mock
    private ScheduleRepository scheduleRepository;
    @Spy
    private ScheduleMapper scheduleMapper = new ScheduleMapperImpl();
    @Mock
    private TasksService tasksService;
    @Mock
    private UsersRepository usersRepository;
    @InjectMocks
    private ScheduleServiceImpl scheduleService;

    private Task task(){
        Task t = new Task();
        t.setId(UUID.randomUUID());
        return t;
    }

    private Schedule schedule(Instant start){
        Schedule s = new Schedule();
        s.setId(UUID.randomUUID());
        s.setStartDateTime(start);
        s.setEndDateTime(start.plus(1, ChronoUnit.HOURS));
        s.setNotes("Bring water");
        s.setTask(task());
        return s;
    }

    @Test
    void create_LinksTaskAndOwner() {
        Users owner = new Users();
        Task task = task();
        Instant start = Instant.now().plus(1, ChronoUnit.DAYS);
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(tasksService.findOwnedTask(task.getId(), EMAIL)).thenReturn(task);

        ScheduleResponseDto result = scheduleService.create(task.getId(),
                new CreateScheduleDto(start, start.plus(1, ChronoUnit.HOURS), "Bring water"), EMAIL);

        ArgumentCaptor<Schedule> captor = ArgumentCaptor.forClass(Schedule.class);
        verify(scheduleRepository).save(captor.capture());
        assertSame(owner, captor.getValue().getOwner());
        assertSame(task, captor.getValue().getTask());
        assertEquals(task.getId(), result.taskId());
        assertEquals(start, result.startDateTime());
        assertEquals("Bring water", result.notes());
    }

    @Test
    void create_TaskNotOwned_Throws() {
        UUID taskId = UUID.randomUUID();
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(new Users()));
        when(tasksService.findOwnedTask(taskId, EMAIL)).thenThrow(new TaskNotFoundException("Task not found"));

        assertThrows(TaskNotFoundException.class,
                () -> scheduleService.create(taskId, new CreateScheduleDto(Instant.now(), null, null), EMAIL));
        verify(scheduleRepository, never()).save(any());
    }

    @Test
    void create_UserNotFound_Throws() {
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class,
                () -> scheduleService.create(UUID.randomUUID(), new CreateScheduleDto(Instant.now(), null, null), EMAIL));
    }

    @Test
    void getSchedule_NotOwned_Throws() {
        UUID id = UUID.randomUUID();
        when(scheduleRepository.findByIdAndOwnerEmail(id, EMAIL)).thenReturn(Optional.empty());

        ScheduleNotFoundException e = assertThrows(ScheduleNotFoundException.class, () -> scheduleService.getSchedule(id, EMAIL));
        assertEquals("Schedule not found", e.getMessage());
    }

    @Test
    void listSchedules_MapsPage() {
        Pageable pageable = PageRequest.of(0, 10);
        Schedule s = schedule(Instant.now());
        when(scheduleRepository.listSchedules(EMAIL, null, pageable)).thenReturn(new PageImpl<>(List.of(s), pageable, 1));

        Page<ScheduleResponseDto> result = scheduleService.listSchedules(EMAIL, null, pageable);

        assertEquals(s.getId(), result.getContent().get(0).id());
        assertEquals(s.getTask().getId(), result.getContent().get(0).taskId());
    }

    @Test
    void updateSchedule_OnlyChangesProvidedFields() {
        Instant start = Instant.now();
        Schedule s = schedule(start);
        Task originalTask = s.getTask();
        when(scheduleRepository.findByIdAndOwnerEmail(s.getId(), EMAIL)).thenReturn(Optional.of(s));

        ScheduleResponseDto result = scheduleService.updateSchedule(s.getId(), new UpdateScheduleDto(null, null, "Stretch first"), EMAIL);

        assertEquals("Stretch first", result.notes());
        assertEquals(start, result.startDateTime());
        assertSame(originalTask, s.getTask());
        verify(scheduleRepository).save(s);
    }

    @Test
    void deleteSchedule_DeletesOwned() {
        Schedule s = schedule(Instant.now());
        when(scheduleRepository.findByIdAndOwnerEmail(s.getId(), EMAIL)).thenReturn(Optional.of(s));

        scheduleService.deleteSchedule(s.getId(), EMAIL);

        verify(scheduleRepository).delete(s);
    }

    @Test
    void deleteSchedule_NotOwned_Throws() {
        UUID id = UUID.randomUUID();
        when(scheduleRepository.findByIdAndOwnerEmail(id, EMAIL)).thenReturn(Optional.empty());

        assertThrows(ScheduleNotFoundException.class, () -> scheduleService.deleteSchedule(id, EMAIL));
        verify(scheduleRepository, never()).delete(any());
    }
}
