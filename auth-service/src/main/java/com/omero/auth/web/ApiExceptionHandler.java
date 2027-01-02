package com.omero.auth.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<Map<String, Object>> unauthorized(SecurityException ex) {
        if ("Partner not approved".equals(ex.getMessage())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "success", false,
                    "message", "Partner not approved"
            ));
        }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                "success", false,
                "message", "Invalid credentials"
        ));
    }

    @ExceptionHandler(PlanNotAvailableException.class)
    public ResponseEntity<Map<String, Object>> planNotAvailable(PlanNotAvailableException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "success", false,
                "message", "Plan not available yet"
        ));
    }

    @ExceptionHandler(RefundNotAvailableException.class)
    public ResponseEntity<Map<String, Object>> refundNotAvailable(RefundNotAvailableException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "success", false,
                "message", "Refund not available"
        ));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> badRequest(IllegalArgumentException ex) {
        String msg = safeClientMessage(ex.getMessage());
        HttpStatus status = "Email already registered".equals(ex.getMessage())
                ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of("success", false, "message", msg));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> unavailable(IllegalStateException ex) {
        log.warn("Unavailable");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                "success", false,
                "message", "Service unavailable"
        ));
    }

    @ExceptionHandler(DataAccessResourceFailureException.class)
    public ResponseEntity<Map<String, Object>> dbUnavailable(DataAccessResourceFailureException ex) {
        log.warn("Partner database unavailable");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                "success", false,
                "message", "Service unavailable"
        ));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> conflict(DataIntegrityViolationException ex) {
        log.warn("Integrity violation");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "success", false,
                "message", "Resource already exists"
        ));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (FieldError err : ex.getBindingResult().getFieldErrors()) {
            fields.put(err.getField(), err.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "message", "Invalid request",
                "fields", fields
        ));
    }

    private static String safeClientMessage(String raw) {
        if (raw == null) {
            return "Invalid request";
        }
        return switch (raw) {
            case "Passwords do not match",
                 "Password too short",
                 "Email already registered",
                 "Invalid vertical",
                 "Invalid country",
                 "Invalid code",
                 "Too many attempts",
                 "Terms and conditions must be accepted",
                 "DPA must be accepted",
                 "Partner not found",
                 "Partner program is not open",
                 "Contract template not available",
                 "Contract not published",
                 "Contract must be accepted",
                 "Contract version outdated",
                 "DPA must be signed",
                 "Signature missing mandatory declarations",
                 "Use password or Google to link this account",
                 "Invalid booking notification email",
                 "Invalid catalog URL",
                 "Repeat catalog test",
                 "Invalid onboarding profile",
                 "Invalid contact request",
                 "Security verification failed" -> raw;
            default -> "Invalid request";
        };
    }
}
