
package com.employee.transport;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    
@ExceptionHandler(IllegalArgumentException.class)
public ResponseEntity<Map<String, String>> handleIllegalArgument(
        IllegalArgumentException exception) {

    String message = exception.getMessage();

    HttpStatus status = HttpStatus.BAD_REQUEST;

    if (message != null) {
    if (message.startsWith("Pickup area not found with ID:")) {
        status = HttpStatus.NOT_FOUND;
    } else if (
            message.startsWith("Page number must be")
                    || message.startsWith("Page size must be")
                    || message.startsWith("Invalid sort field")
                    || message.startsWith("Invalid sort direction")
                    || message.startsWith("Shift must be")
                    || message.startsWith("Direction must be")
    ) {
        status = HttpStatus.BAD_REQUEST;
    }
}
    Map<String, String> error = new HashMap<>();
    error.put("error", message);

    return ResponseEntity.status(status).body(error);
}


    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationErrors(
            MethodArgumentNotValidException exception) {

        Map<String, String> errors = new HashMap<>();

        exception.getBindingResult().getFieldErrors().forEach(fieldError ->
                errors.putIfAbsent(
                        fieldError.getField(),
                        fieldError.getDefaultMessage()
                )
        );

        return ResponseEntity.badRequest().body(errors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleInvalidRequestBody(
            HttpMessageNotReadableException exception) {

        Map<String, String> error = new HashMap<>();
        error.put("error", "Invalid request body or date format.");

        return ResponseEntity.badRequest().body(error);
    }

    
  
@ExceptionHandler(DataIntegrityViolationException.class)
public ResponseEntity<Map<String, String>> handleDataIntegrityViolation(
        DataIntegrityViolationException exception) {

    Map<String, String> error = new HashMap<>();
    error.put(
            "error",
            "A unique field already exists or the data violates a database constraint. Please check your input."
    );

    return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
}


}
