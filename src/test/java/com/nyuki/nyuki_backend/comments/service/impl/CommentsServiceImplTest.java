package com.nyuki.nyuki_backend.comments.service.impl;

import com.nyuki.nyuki_backend.comments.dto.CommentResponseDto;
import com.nyuki.nyuki_backend.comments.dto.CreateCommentDto;
import com.nyuki.nyuki_backend.comments.entity.Comment;
import com.nyuki.nyuki_backend.comments.mapper.CommentsMapper;
import com.nyuki.nyuki_backend.comments.repository.CommentsRepository;
import com.nyuki.nyuki_backend.common.exceptions.TaskNotFoundException;
import com.nyuki.nyuki_backend.common.exceptions.UserNotFoundException;
import com.nyuki.nyuki_backend.tasks.entity.Task;
import com.nyuki.nyuki_backend.tasks.service.TasksService;
import com.nyuki.nyuki_backend.users.entity.Users;
import com.nyuki.nyuki_backend.users.repository.UsersRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommentsServiceImplTest {

    private static final String EMAIL = "kelvin@nyuki.com";

    @Mock
    private CommentsRepository commentsRepository;
    @Mock
    private CommentsMapper commentsMapper;
    @Mock
    private TasksService tasksService;
    @Mock
    private UsersRepository usersRepository;
    @InjectMocks
    private CommentsServiceImpl commentsService;

    @Test
    void create_SetsAuthorAndTask() {
        UUID taskId = UUID.randomUUID();
        Task task = new Task();
        Users author = new Users();
        CreateCommentDto dto = new CreateCommentDto("Great progress");
        Comment comment = new Comment();
        CommentResponseDto expected = mock(CommentResponseDto.class);
        when(tasksService.findOwnedTask(taskId, EMAIL)).thenReturn(task);
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(author));
        when(commentsMapper.toComment(dto)).thenReturn(comment);
        when(commentsMapper.toDto(comment)).thenReturn(expected);

        CommentResponseDto result = commentsService.create(taskId, EMAIL, dto);

        assertSame(expected, result);
        assertSame(author, comment.getAuthor());
        assertSame(task, comment.getTask());
        verify(commentsRepository).save(comment);
    }

    @Test
    void create_TaskNotOwned_Throws() {
        UUID taskId = UUID.randomUUID();
        when(tasksService.findOwnedTask(taskId, EMAIL)).thenThrow(new TaskNotFoundException("Task not found"));

        assertThrows(TaskNotFoundException.class,
                () -> commentsService.create(taskId, EMAIL, new CreateCommentDto("Great progress")));
        verifyNoInteractions(commentsRepository);
    }

    @Test
    void listComments_ReturnsMappedCommentsForTask() {
        UUID taskId = UUID.randomUUID();
        Task task = new Task();
        Comment c1 = new Comment();
        Comment c2 = new Comment();
        when(tasksService.findOwnedTask(taskId, EMAIL)).thenReturn(task);
        when(commentsRepository.findByTaskOrderByCreatedAtAsc(task)).thenReturn(List.of(c1, c2));
        when(commentsMapper.toDto(any(Comment.class))).thenReturn(mock(CommentResponseDto.class));

        assertEquals(2, commentsService.listComments(taskId, EMAIL).size());
    }

    @Test
    void deleteComment_DeletesOwnComment() {
        UUID commentId = UUID.randomUUID();
        Comment comment = new Comment();
        when(commentsRepository.findByIdAndAuthorEmail(commentId, EMAIL)).thenReturn(Optional.of(comment));

        commentsService.deleteComment(commentId, EMAIL);

        verify(commentsRepository).delete(comment);
    }

    @Test
    void deleteComment_NotAuthor_Throws() {
        UUID commentId = UUID.randomUUID();
        when(commentsRepository.findByIdAndAuthorEmail(commentId, EMAIL)).thenReturn(Optional.empty());

        // Current behaviour; a missing comment should really raise a dedicated 404 exception
        assertThrows(UserNotFoundException.class, () -> commentsService.deleteComment(commentId, EMAIL));
        verify(commentsRepository, never()).delete(any());
    }
}
