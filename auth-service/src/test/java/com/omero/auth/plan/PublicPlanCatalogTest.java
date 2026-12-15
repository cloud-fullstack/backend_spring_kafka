package com.omero.auth.plan;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        assertEquals(6000, feat.get("messages_month"));
        assertEquals(800, feat.get("voice_minutes"));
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
        assertEquals(25000, t.messagesMonth());
        assertEquals(2000, t.voiceMinutes());
        assertEquals(20000, PublicPlanCatalog.tier("gold", "vehicle_rental").messagesMonth());
    }

    @Test
    void conversationCapFollowsPrezziEstimate() {
        assertEquals(429, PublicPlanCatalog.conversationCap(1500));
        assertEquals(0, PublicPlanCatalog.conversationCap(null));
        assertTrue(PublicPlanCatalog.isPublishing("casa-editrice"));
    }

    @Test
    void studioUsesOwnListino() {
        PublicPlanCatalog.Tier silver = PublicPlanCatalog.tier("silver", "studio_documenti");
        assertEquals(new BigDecimal("45.00"), silver.monthlyEur());
        assertEquals(5000, silver.messagesMonth());
        assertEquals(300, silver.voiceMinutes());
        assertEquals(new BigDecimal("69.00"), PublicPlanCatalog.tier("silver", "ecommerce").monthlyEur());
    }
}
