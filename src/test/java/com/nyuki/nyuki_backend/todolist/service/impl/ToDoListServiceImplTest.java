package com.nyuki.nyuki_backend.todolist.service.impl;

import com.nyuki.nyuki_backend.common.exceptions.TaskNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.ToDoListNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.UserNotFoundException;
import com.nyuki.nyuki_backend.tasks.entity.Task;
import com.nyuki.nyuki_backend.tasks.repository.TasksRepository;
import com.nyuki.nyuki_backend.todolist.dto.CreateToDoListDto;
import com.nyuki.nyuki_backend.todolist.dto.ToDoListResponseDto;
import com.nyuki.nyuki_backend.todolist.dto.UpdateToDoListDto;
import com.nyuki.nyuki_backend.todolist.entity.ToDoList;
import com.nyuki.nyuki_backend.todolist.mapper.ToDoListMapper;
import com.nyuki.nyuki_backend.todolist.mapper.ToDoListMapperImpl;
import com.nyuki.nyuki_backend.todolist.repository.ToDoListRepository;
import com.nyuki.nyuki_backend.users.entity.Users;
import com.nyuki.nyuki_backend.users.repository.UsersRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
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
class ToDoListServiceImplTest {

    private static final String EMAIL = "kelvin@nyuki.com";

    @Mock
    private ToDoListRepository toDoListRepository;
    @Spy
    private ToDoListMapper toDoListMapper = new ToDoListMapperImpl();
    @Mock
    private TasksRepository tasksRepository;
    @Mock
    private UsersRepository usersRepository;
    @InjectMocks
    private ToDoListServiceImpl toDoListService;

    private Task task(){
        Task t = new Task();
        t.setId(UUID.randomUUID());
        return t;
    }

    private ToDoList list(Task task){
        ToDoList l = new ToDoList();
        l.setId(UUID.randomUUID());
        l.setTitle("Packing list");
        l.setTask(task);
        return l;
    }

    @Test
    void create_WithoutTask() {
        Users owner = new Users();
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));

        ToDoListResponseDto result = toDoListService.create(new CreateToDoListDto("Packing list", null), EMAIL);

        ArgumentCaptor<ToDoList> captor = ArgumentCaptor.forClass(ToDoList.class);
        verify(toDoListRepository).save(captor.capture());
        assertSame(owner, captor.getValue().getOwner());
        assertNull(result.taskId());
        assertEquals("Packing list", result.title());
        verifyNoInteractions(tasksRepository);
    }

    @Test
    void create_WithOwnedTask() {
        Task task = task();
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(new Users()));
        when(tasksRepository.findByIdAndOwnerEmail(task.getId(), EMAIL)).thenReturn(Optional.of(task));

        ToDoListResponseDto result = toDoListService.create(new CreateToDoListDto("Packing list", task.getId()), EMAIL);

        assertEquals(task.getId(), result.taskId());
    }

    @Test
    void create_WithForeignTask_Throws() {
        UUID taskId = UUID.randomUUID();
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(new Users()));
        when(tasksRepository.findByIdAndOwnerEmail(taskId, EMAIL)).thenReturn(Optional.empty());

        assertThrows(TaskNotFoundException.class,
                () -> toDoListService.create(new CreateToDoListDto("Packing list", taskId), EMAIL));
        verify(toDoListRepository, never()).save(any());
    }

    @Test
    void create_UserNotFound_Throws() {
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class,
                () -> toDoListService.create(new CreateToDoListDto("Packing list", null), EMAIL));
    }

    @Test
    void getToDoLists_MapsPage() {
        Pageable pageable = PageRequest.of(0, 10);
        ToDoList l = list(null);
        when(toDoListRepository.searchByOwner(EMAIL, "pack", null, pageable)).thenReturn(new PageImpl<>(List.of(l), pageable, 1));

        assertEquals(l.getId(), toDoListService.getToDoLists(EMAIL, "pack", null, pageable).getContent().get(0).id());
    }

    @Test
    void update_TitleOnly_KeepsTask() {
        Task task = task();
        ToDoList l = list(task);
        when(toDoListRepository.findByIdAndOwnerEmail(l.getId(), EMAIL)).thenReturn(Optional.of(l));

        ToDoListResponseDto result = toDoListService.update(l.getId(), new UpdateToDoListDto("Groceries", null), EMAIL);

        assertEquals("Groceries", result.title());
        assertEquals(task.getId(), result.taskId());
        verifyNoInteractions(tasksRepository);
    }

    @Test
    void update_MovesToAnotherTask() {
        ToDoList l = list(task());
        Task newTask = task();
        when(toDoListRepository.findByIdAndOwnerEmail(l.getId(), EMAIL)).thenReturn(Optional.of(l));
        when(tasksRepository.findByIdAndOwnerEmail(newTask.getId(), EMAIL)).thenReturn(Optional.of(newTask));

        ToDoListResponseDto result = toDoListService.update(l.getId(), new UpdateToDoListDto(null, newTask.getId()), EMAIL);

        assertEquals(newTask.getId(), result.taskId());
        verify(toDoListRepository).save(l);
    }

    @Test
    void findOwnedToDoList_NotOwned_Throws() {
        UUID id = UUID.randomUUID();
        when(toDoListRepository.findByIdAndOwnerEmail(id, EMAIL)).thenReturn(Optional.empty());

        ToDoListNotFoundException e = assertThrows(ToDoListNotFoundException.class,
                () -> toDoListService.findOwnedToDoList(id, EMAIL));
        assertEquals("To-do list not found", e.getMessage());
    }

    @Test
    void delete_DeletesOwned() {
        ToDoList l = list(null);
        when(toDoListRepository.findByIdAndOwnerEmail(l.getId(), EMAIL)).thenReturn(Optional.of(l));

        toDoListService.delete(l.getId(), EMAIL);

        verify(toDoListRepository).delete(l);
    }
}
