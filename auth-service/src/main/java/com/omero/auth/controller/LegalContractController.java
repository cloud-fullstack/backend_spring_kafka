package com.omero.auth.controller;

import com.omero.auth.service.DirectContractQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/legal")
@RequiredArgsConstructor
public class LegalContractController {

    private final DirectContractQuery query;

    @GetMapping("/direct-contract")
    public ResponseEntity<Map<String, Object>> directContract(
            @RequestParam(required = false) String lang,
            @RequestParam(required = false) String country) {
        return ResponseEntity.ok(query.find(lang, country));
    }
}
