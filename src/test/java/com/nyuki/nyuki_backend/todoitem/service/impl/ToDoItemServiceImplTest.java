package com.nyuki.nyuki_backend.todoitem.service.impl;

import com.nyuki.nyuki_backend.common.exceptions.ToDoItemNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.ToDoListNotFoundException;
import com.nyuki.nyuki_backend.todoitem.dto.CreateToDoItemDto;
import com.nyuki.nyuki_backend.todoitem.dto.ToDoItemResponseDto;
import com.nyuki.nyuki_backend.todoitem.dto.UpdateToDoItemDto;
import com.nyuki.nyuki_backend.todoitem.entity.ToDoItem;
import com.nyuki.nyuki_backend.todoitem.mapper.ToDoItemMapper;
import com.nyuki.nyuki_backend.todoitem.mapper.ToDoItemMapperImpl;
import com.nyuki.nyuki_backend.todoitem.repository.ToDoItemRepository;
import com.nyuki.nyuki_backend.todolist.entity.ToDoList;
import com.nyuki.nyuki_backend.todolist.service.ToDoListService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ToDoItemServiceImplTest {

    private static final String EMAIL = "kelvin@nyuki.com";

    @Mock
    private ToDoItemRepository toDoItemRepository;
    @Spy
    private ToDoItemMapper toDoItemMapper = new ToDoItemMapperImpl();
    @Mock
    private ToDoListService toDoListService;
    @InjectMocks
    private ToDoItemServiceImpl toDoItemService;

    private ToDoList list;

    @BeforeEach
    void setUp(){
        list = new ToDoList();
        list.setId(UUID.randomUUID());
        when(toDoListService.findOwnedToDoList(list.getId(), EMAIL)).thenReturn(list);
    }

    private ToDoItem item(String description, boolean completed){
        ToDoItem i = new ToDoItem();
        i.setId(UUID.randomUUID());
        i.setDescription(description);
        i.setCompleted(completed);
        i.setToDoList(list);
        return i;
    }

    @Test
    void create_NullCompleted_DefaultsToFalse() {
        ToDoItemResponseDto result = toDoItemService.create(list.getId(), new CreateToDoItemDto("Pack socks", null), EMAIL);

        assertFalse(result.completed());
        assertEquals("Pack socks", result.description());
        assertEquals(list.getId(), result.toDoListId());
        verify(toDoItemRepository).save(any(ToDoItem.class));
    }

    @Test
    void create_CompletedTrue_IsKept() {
        ToDoItemResponseDto result = toDoItemService.create(list.getId(), new CreateToDoItemDto("Pack socks", true), EMAIL);

        assertTrue(result.completed());
    }

    @Test
    void create_ListNotOwned_Throws() {
        UUID foreignList = UUID.randomUUID();
        when(toDoListService.findOwnedToDoList(foreignList, EMAIL)).thenThrow(new ToDoListNotFoundException("To-do list not found"));

        assertThrows(ToDoListNotFoundException.class,
                () -> toDoItemService.create(foreignList, new CreateToDoItemDto("Pack socks", null), EMAIL));
        verify(toDoItemRepository, never()).save(any());
    }

    @Test
    void getToDoItems_NoFilter_ReturnsAll() {
        when(toDoItemRepository.findByToDoListOrderByCreatedAtAsc(list))
                .thenReturn(List.of(item("Pack socks", false), item("Pack shoes", true)));

        List<ToDoItemResponseDto> result = toDoItemService.getToDoItems(list.getId(), null, EMAIL);

        assertEquals(2, result.size());
        verify(toDoItemRepository, never()).findByToDoListAndCompletedOrderByCreatedAtAsc(any(), anyBoolean());
    }

    @Test
    void getToDoItems_CompletedFilter_UsesFilteredQuery() {
        when(toDoItemRepository.findByToDoListAndCompletedOrderByCreatedAtAsc(list, true))
                .thenReturn(List.of(item("Pack shoes", true)));

        List<ToDoItemResponseDto> result = toDoItemService.getToDoItems(list.getId(), true, EMAIL);

        assertEquals(1, result.size());
        assertTrue(result.get(0).completed());
    }

    @Test
    void update_TogglesCompletedOnly() {
        ToDoItem i = item("Pack socks", false);
        when(toDoItemRepository.findByIdAndToDoList(i.getId(), list)).thenReturn(Optional.of(i));

        ToDoItemResponseDto result = toDoItemService.update(list.getId(), i.getId(), new UpdateToDoItemDto(null, true), EMAIL);

        assertTrue(result.completed());
        assertEquals("Pack socks", result.description());
        verify(toDoItemRepository).save(i);
    }

    @Test
    void getToDoItem_NotInList_Throws() {
        UUID itemId = UUID.randomUUID();
        when(toDoItemRepository.findByIdAndToDoList(itemId, list)).thenReturn(Optional.empty());

        ToDoItemNotFoundException e = assertThrows(ToDoItemNotFoundException.class,
                () -> toDoItemService.getToDoItem(list.getId(), itemId, EMAIL));
        assertEquals("To-do item not found", e.getMessage());
    }

    @Test
    void delete_DeletesItem() {
        ToDoItem i = item("Pack socks", false);
        when(toDoItemRepository.findByIdAndToDoList(i.getId(), list)).thenReturn(Optional.of(i));

        toDoItemService.delete(list.getId(), i.getId(), EMAIL);

        verify(toDoItemRepository).delete(i);
    }
}
