package com.omero.auth.plan;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublicPlanCatalogTest {

    @Test
    void overlayUsesMessagesNotSizeAndKeepsSilverAt69() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", "silver");
        row.put("price", new BigDecimal("45.00"));
        row.put("features", Map.of("chat_conversations", 1000, "voice_minutes", 0));
        PublicPlanCatalog.overlay(row, "ecommerce");
        assertEquals(new BigDecimal("69.00"), row.get("price"));
        @SuppressWarnings("unchecked")
        Map<String, Object> feat = (Map<String, Object>) row.get("features");
        assertEquals(6600, feat.get("messages_month"));
        assertEquals(330, feat.get("voice_minutes"));
        assertEquals(true, feat.get("voice_replies"));
        assertEquals("available", feat.get("status"));
    }

    @Test
    void platinumIsUnlimitedFairUse() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", "platinum");
        row.put("features", Map.of());
        PublicPlanCatalog.overlay(row, "medical");
        @SuppressWarnings("unchecked")
        Map<String, Object> feat = (Map<String, Object>) row.get("features");
        assertEquals(-1, feat.get("messages_month"));
        assertEquals(-1, feat.get("voice_minutes"));
        assertEquals(0, feat.get("chat_conversations"));
        assertEquals(true, feat.get("phone_coming_soon"));
    }

    @Test
    void publishingKeepsSectorMessageCaps() {
        PublicPlanCatalog.Tier t = PublicPlanCatalog.tier("gold", "publishing");
        assertEquals(28500, t.messagesMonth());
        assertEquals(1000, t.voiceMinutes());
        assertEquals(22000, PublicPlanCatalog.tier("gold", "vehicle_rental").messagesMonth());
    }

    @Test
    void conversationCapFollowsPrezziEstimate() {
        assertEquals(486, PublicPlanCatalog.conversationCap(1700));
        assertEquals(0, PublicPlanCatalog.conversationCap(null));
        assertTrue(PublicPlanCatalog.isPublishing("casa-editrice"));
        assertEquals("publishing", PublicPlanCatalog.profileFor("casa_editrice"));
        assertEquals("default", PublicPlanCatalog.profileFor("legal"));
        assertEquals(new BigDecimal("69.00"), PublicPlanCatalog.tier("silver", "legal").monthlyEur());
    }

    @Test
    void studioUsesOwnListino() {
        PublicPlanCatalog.Tier silver = PublicPlanCatalog.tier("silver", "studio_documenti");
        assertEquals(new BigDecimal("45.00"), silver.monthlyEur());
        assertEquals(5500, silver.messagesMonth());
        assertEquals(330, silver.voiceMinutes());
        assertEquals(new BigDecimal("69.00"), PublicPlanCatalog.tier("silver", "ecommerce").monthlyEur());
    }

    @Test
    void missingPlanPriceFailsLoudly() throws Exception {
        var root = new ObjectMapper().readTree("{\"plans\":{\"default\":{}}}");
        assertThrows(IllegalStateException.class, () -> PublicPlanCatalog.requirePriced(root.path("plans").path("documents").path("silver"), "documents.silver"));
        assertThrows(IllegalStateException.class, () -> PublicPlanCatalog.validate(root));
    }

    @Test
    void stringQuotaFailsLoudly() throws Exception {
        var plan = new ObjectMapper().readTree(
                "{\"price\":29,\"messages\":\"1700\",\"voiceMinutes\":140}");
        assertThrows(IllegalStateException.class, () -> PublicPlanCatalog.requirePriced(plan, "default.bronze"));
        var ok = new ObjectMapper().readTree(
                "{\"price\":349,\"messages\":null,\"voiceMinutes\":null}");
        PublicPlanCatalog.requirePriced(ok, "default.platinum");
    }
}
