package com.omero.auth.controller;

import com.omero.auth.service.IntegrationRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
public class IntegrationRequestController {

    private final IntegrationRequestService service;

    public IntegrationRequestController(IntegrationRequestService service) {
        this.service = service;
    }

    @PostMapping("/api/integration-requests")
    public ResponseEntity<Map<String, Object>> submit(@RequestBody IntegrationRequestService.Body body) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UUID uid)) {
            throw new SecurityException("Invalid credentials");
        }
        service.fromDashboard(uid, body);
        return ResponseEntity.accepted().body(Map.of("success", true));
    }
}
