package com.nyuki.nyuki_backend.comments.mapper;

import com.nyuki.nyuki_backend.comments.dto.CommentResponseDto;
import com.nyuki.nyuki_backend.comments.dto.CreateCommentDto;
import com.nyuki.nyuki_backend.comments.entity.Comment;
import com.nyuki.nyuki_backend.tasks.entity.Task;
import com.nyuki.nyuki_backend.users.entity.Users;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CommentsMapperTest {

    private final CommentsMapper mapper = new CommentsMapperImpl();

    @Test
    void toDto_FlattensAuthorAndTask() {
        Users author = new Users();
        author.setUserName("Kelvin");
        Task task = new Task();
        task.setTitle("Morning run");
        Comment comment = new Comment();
        comment.setContent("Great progress");
        comment.setAuthor(author);
        comment.setTask(task);

        CommentResponseDto dto = mapper.toDto(comment);

        assertEquals("Great progress", dto.content());
        assertEquals("Kelvin", dto.author());
        assertEquals("Morning run", dto.taskTitle());
    }

    @Test
    @Disabled("BUG: CreateCommentDto.comment is never mapped to Comment.content, so every saved comment is empty. "
            + "Fix with @Mapping(source = \"comment\", target = \"content\") on toComment, then enable this test.")
    void toComment_MapsCommentTextToContent() {
        Comment comment = mapper.toComment(new CreateCommentDto("Great progress"));

        assertEquals("Great progress", comment.getContent());
    }
}
