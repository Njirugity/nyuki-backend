package com.nyuki.nyuki_backend.common.exceptions;

import com.nyuki.nyuki_backend.common.utils.ApiMessageResponse;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private void assertResponse(ResponseEntity<ApiMessageResponse> response, HttpStatus status, String message){
        assertEquals(status, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(status.value(), response.getBody().status());
        assertEquals(message, response.getBody().message());
        assertNotNull(response.getBody().timestamp());
    }

    @Test
    void notFoundExceptions_Return404() {
        assertResponse(handler.goalNotFoundException(new GoalNotFoundException("Goal not found")), HttpStatus.NOT_FOUND, "Goal not found");
        assertResponse(handler.taskNotFoundException(new TaskNotFoundException("Task not found")), HttpStatus.NOT_FOUND, "Task not found");
        assertResponse(handler.strategyNotFoundException(new StrategyNotFoundException("x")), HttpStatus.NOT_FOUND, "x");
        assertResponse(handler.scheduleNotFoundException(new ScheduleNotFoundException("x")), HttpStatus.NOT_FOUND, "x");
        assertResponse(handler.focusSessionNotFoundException(new FocusSessionNotFoundException("x")), HttpStatus.NOT_FOUND, "x");
        assertResponse(handler.toDoListNotFoundException(new ToDoListNotFoundException("x")), HttpStatus.NOT_FOUND, "x");
        assertResponse(handler.toDoItemNotFoundException(new ToDoItemNotFoundException("x")), HttpStatus.NOT_FOUND, "x");
    }

    @Test
    void userExists_Returns409() {
        assertResponse(handler.userExistsException(new UserExistsException("taken")), HttpStatus.CONFLICT, "taken");
    }

    @Test
    void userNotFoundAndInvalidRequest_Return400() {
        assertResponse(handler.userNotFoundException(new UserNotFoundException("User not found")), HttpStatus.BAD_REQUEST, "User not found");
        assertResponse(handler.invalidRequestException(new InvalidRequestException("bad dates")), HttpStatus.BAD_REQUEST, "bad dates");
    }

    @Test
    void badCredentials_Returns401WithGenericMessage() {
        assertResponse(handler.badCredentialsException(new BadCredentialsException("internal detail")),
                HttpStatus.UNAUTHORIZED, "Invalid email or password");
    }

    @Test
    void validationException_ReturnsFirstFieldMessage() throws Exception {
        BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "dto");
        result.addError(new FieldError("dto", "title", "Title required"));
        result.addError(new FieldError("dto", "priority", "Priority required"));
        MethodParameter param = new MethodParameter(Object.class.getMethod("toString"), -1);

        assertResponse(handler.validationException(new MethodArgumentNotValidException(param, result)),
                HttpStatus.BAD_REQUEST, "Title required");
    }

    @Test
    void validationException_WithoutFieldErrors_UsesFallback() throws Exception {
        BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "dto");
        MethodParameter param = new MethodParameter(Object.class.getMethod("toString"), -1);

        assertResponse(handler.validationException(new MethodArgumentNotValidException(param, result)),
                HttpStatus.BAD_REQUEST, "Invalid request");
    }
}
