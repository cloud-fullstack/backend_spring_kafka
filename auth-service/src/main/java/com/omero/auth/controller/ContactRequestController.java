package com.omero.auth.controller;

import com.omero.auth.service.ContactRequestService;
import com.omero.auth.service.PartnerProgramService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class ContactRequestController {

    private final ContactRequestService service;

    public ContactRequestController(ContactRequestService service) {
        this.service = service;
    }

    @PostMapping("/contact-request")
    public ResponseEntity<Map<String, Object>> submit(
            @RequestBody ContactRequestService.ContactRequest body, HttpServletRequest http) {
        service.submit(body, PartnerProgramService.clientIp(http));
        return ResponseEntity.accepted().body(Map.of("success", true));
    }
}
