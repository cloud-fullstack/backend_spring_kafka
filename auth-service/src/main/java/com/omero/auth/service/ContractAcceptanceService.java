package com.omero.auth.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ContractAcceptanceService {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Evidence(
            @JsonProperty("ip") String ip,
            @JsonProperty("userAgent") String userAgent) {}

    private final JdbcTemplate jdbc;
    private final DirectContractQuery query;

    public ContractAcceptanceService(JdbcTemplate jdbc, DirectContractQuery query) {
        this.jdbc = jdbc;
        this.query = query;
    }

    /**
     * Prima di creare tenant e utente. Serve una coppia in {@code legal_documents}:
     * {@code status = 'approved'}, {@code body_markdown} non null, hash SHA-256 del body
     * uguale a {@code body_sha256}, {@code version} = {@link SectorOnboarding#CONTRACT_VERSION} (1.4),
     * {@code language} = lang (es. it), e due {@code doc_type}:
     * {@code direct_master} con {@code country IS NULL}, {@code country_schedule} con {@code country}
     * (es. IT). SELECT solo quelle colonne; le bozze e {@code reviewed_by} non entrano.
     */
    public void requirePublished(String lang, String country) {
        requirePair(query.documents(lang, country));
    }

    /** Dopo il salvataggio di tenant e utente. Idempotente (tenant, documento). */
    public void record(UUID tenantId, UUID userId, String lang, String country,
                       String source, Evidence ev) {
        List<Map<String, Object>> docs = requirePair(query.documents(lang, country));
        for (Map<String, Object> d : docs) {
            jdbc.update("""
                INSERT INTO tenant_contract_acceptances
                  (tenant_id, user_id, legal_document_id, doc_type, version, language,
                   country, body_sha256, source, ip_address, user_agent)
                VALUES (?,?,?,?,?,?,?,?,?,CAST(? AS inet),?)
                ON CONFLICT (tenant_id, legal_document_id) DO NOTHING
                """,
                tenantId, userId, d.get("id"), d.get("doc_type"), d.get("version"),
                lang, country, d.get("body_sha256"), source,
                PartnerProgramService.inetOrNull(ev == null ? null : ev.ip()),
                ev == null ? null : ev.userAgent());
        }
    }

    private static List<Map<String, Object>> requirePair(List<Map<String, Object>> docs) {
        boolean master = docs.stream().anyMatch(d -> "direct_master".equals(d.get("doc_type")));
        boolean sched = docs.stream().anyMatch(d -> "country_schedule".equals(d.get("doc_type")));
        if (!master || !sched || docs.stream().anyMatch(d ->
                !SectorOnboarding.CONTRACT_VERSION.equals(String.valueOf(d.get("version"))))) {
            throw new IllegalArgumentException("Contract not published");
        }
        return docs;
    }
}
