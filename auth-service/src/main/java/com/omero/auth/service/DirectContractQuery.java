package com.omero.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Testo del Contratto diretto per {@code /terms}: righe {@code approved} in legal_documents.
 * Le bozze ({@code draft}) solo se {@code legal.direct-contract.include-draft=true} (mai in PROD).
 * Finché non c'è un modello per paese/lingua, {@code available} è false.
 */
@Service
public class DirectContractQuery {

    private static final Logger log = LoggerFactory.getLogger(DirectContractQuery.class);

    private final JdbcTemplate jdbc;
    private final boolean includeDraft;

    public DirectContractQuery(
            JdbcTemplate jdbc,
            @Value("${legal.direct-contract.include-draft:false}") boolean includeDraft) {
        this.jdbc = jdbc;
        this.includeDraft = includeDraft;
    }

    public Map<String, Object> find(String rawLang, String rawCountry) {
        String lang = rawLang == null ? "" : rawLang.trim().toLowerCase(Locale.ROOT);
        String country = rawCountry == null ? "" : rawCountry.trim().toUpperCase(Locale.ROOT);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("available", false);
        out.put("lang", lang);
        out.put("country", country);
        out.put("version", SectorOnboarding.CONTRACT_VERSION);
        out.put("kind", "direct");
        if (lang.isEmpty() || country.isEmpty()) {
            return out;
        }
        try {
            List<Map<String, Object>> docs = documents(lang, country);
            if (docs.size() != 2) {
                return out;
            }
            Map<String, Object> master = docs.get(0);
            Map<String, Object> sched = docs.get(1);
            String body = master.get("body_markdown") + "\n\n---\n\n" + sched.get("body_markdown");
            out.put("available", true);
            out.put("title", sched.get("title"));
            out.put("version", sched.get("version"));
            out.put("bodySha256", master.get("body_sha256") + "+" + sched.get("body_sha256"));
            out.put("body", body);
            return out;
        } catch (DataAccessException e) {
            log.warn("legal_documents unavailable for direct contract");
            return out;
        }
    }

    public List<Map<String, Object>> documents(String lang, String country) {
        try {
            Map<String, Object> m = latest("direct_master", lang, country);
            Map<String, Object> s = latest("country_schedule", lang, country);
            return (m == null || s == null) ? List.of() : List.of(m, s);
        } catch (DataAccessException e) {
            log.warn("legal_documents unavailable for direct contract");
            return List.of();
        }
    }

    private Map<String, Object> latest(String docType, String lang, String country) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, doc_type, title, version, language, country, body_markdown, body_sha256
                  FROM legal_documents
                 WHERE (status = 'approved' OR (status = 'draft' AND ?))
                   AND doc_type = ? AND language = ?
                   AND version = ?
                   AND body_markdown IS NOT NULL
                   AND (country = ? OR (? = 'direct_master' AND country IS NULL))
                 ORDER BY CASE WHEN status = 'approved' THEN 0 ELSE 1 END
                 LIMIT 1
                """, includeDraft, docType, lang, SectorOnboarding.CONTRACT_VERSION, country, docType);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> r = rows.get(0);
        String body = String.valueOf(r.get("body_markdown"));
        if (!PartnerProgramService.sha256Hex(body).equals(String.valueOf(r.get("body_sha256")).trim())) {
            log.warn("legal_documents hash mismatch for {}", docType);
            return null;
        }
        return r;
    }
}
