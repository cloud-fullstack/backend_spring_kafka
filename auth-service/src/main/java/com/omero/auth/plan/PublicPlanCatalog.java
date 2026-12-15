package com.omero.auth.plan;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Listino pubblico (pagina Prezzi): il piano è messaggi + minuti voce, non la dimensione.
 * La fascia (camere, veicoli, titoli…) vale solo per attivazione/integrazione una tantum.
 * Overlay su GET /api/billing/plans: non cambia {@code stripe_price_id} né l'addebito Stripe.
 * Unlimited in questo overlay: {@code messages_month}/{@code voice_minutes} = -1 (la UI SPA
 * usa {@code n < 0}). In Python {@code plans.py} lo stesso significa 0 (cap &lt;= 0 → no limit).
 */
public final class PublicPlanCatalog {

    public record Tier(
            String code,
            BigDecimal monthlyEur,
            Integer messagesMonth,
            Integer voiceMinutes,
            boolean phoneComingSoon) {}

    private static final Tier[] STD = {
        new Tier("bronze", bd(29), 1500, 150, false),
        new Tier("silver", bd(69), 6000, 800, false),
        new Tier("gold", bd(149), 20000, 3000, true),
        new Tier("platinum", bd(349), null, null, true),
    };

    private static final Tier[] PUBLISHING = {
        new Tier("bronze", bd(29), 2000, 150, false),
        new Tier("silver", bd(69), 8000, 600, false),
        new Tier("gold", bd(149), 25000, 2000, true),
        new Tier("platinum", bd(349), null, null, true),
    };

    private static final Tier[] STUDIO = {
        new Tier("bronze", bd(29), 1000, 120, false),
        new Tier("silver", bd(45), 5000, 300, false),
        new Tier("gold", bd(99), 20000, 900, true),
        new Tier("platinum", bd(219), null, null, true),
    };

    private PublicPlanCatalog() {}

    public static Tier tier(String code, String sector) {
        String c = code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
        for (Tier t : sectorTable(sector)) {
            if (t.code().equals(c)) {
                return t;
            }
        }
        return null;
    }

    static Tier[] sectorTable(String sector) {
        if (isPublishing(sector)) {
            return PUBLISHING;
        }
        if (isStudio(sector)) {
            return STUDIO;
        }
        return STD;
    }

    public static int conversationCap(Integer messagesMonth) {
        if (messagesMonth == null || messagesMonth <= 0) {
            return 0;
        }
        return Math.max(1, Math.round(messagesMonth / 3.5f));
    }

    public static void overlay(Map<String, Object> row, String sector) {
        if (row == null) {
            return;
        }
        Object code = row.get("code");
        Tier t = tier(code == null ? "" : code.toString(), sector);
        if (t == null) {
            return;
        }
        row.put("price", t.monthlyEur());
        @SuppressWarnings("unchecked")
        Map<String, Object> feat = row.get("features") instanceof Map<?, ?> m
                ? new LinkedHashMap<>((Map<String, Object>) m)
                : new LinkedHashMap<>();
        if (t.messagesMonth() == null) {
            feat.put("messages_month", -1);
            feat.put("chat_conversations", 0);
        } else {
            feat.put("messages_month", t.messagesMonth());
            feat.put("chat_conversations", conversationCap(t.messagesMonth()));
        }
        if (t.voiceMinutes() == null) {
            feat.put("voice_minutes", -1);
        } else {
            feat.put("voice_minutes", t.voiceMinutes());
        }
        feat.put("voice_replies", true);
        feat.put("text_chat", true);
        feat.put("catalog", true);
        feat.put("analytics", !"bronze".equals(t.code()));
        feat.put("phone_coming_soon", t.phoneComingSoon());
        feat.put("voip", t.phoneComingSoon());
        feat.put("status", "available");
        row.put("features", feat);
    }

    static boolean isPublishing(String sector) {
        String s = normSector(sector);
        return s.equals("publishing") || s.equals("casa_editrice") || s.equals("publisher")
                || s.equals("editoria");
    }

    static boolean isStudio(String sector) {
        String s = normSector(sector);
        return s.equals("studio_documenti") || s.equals("studio") || s.equals("documents")
                || s.equals("documenti");
    }

    private static String normSector(String sector) {
        return sector == null ? "" : sector.trim().toLowerCase(Locale.ROOT).replace('-', '_');
    }

    private static BigDecimal bd(int n) {
        return BigDecimal.valueOf(n).setScale(2);
    }
}
