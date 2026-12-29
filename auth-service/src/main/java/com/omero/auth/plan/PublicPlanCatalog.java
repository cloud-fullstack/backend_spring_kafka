package com.omero.auth.plan;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Listino pubblico (pagina Prezzi): il piano è messaggi + minuti voce + elaborazione AI, non la dimensione.
 * Overlay su GET /api/billing/plans da {@code pricing.json}. Unlimited: messages/voice/AI = -1.
 * {@code aiProcessingMinutes} è quota di listino (display); non è idle del widget.
 */
public final class PublicPlanCatalog {

    public record Tier(
            String code,
            BigDecimal monthlyEur,
            Integer messagesMonth,
            Integer voiceMinutes,
            Integer aiProcessingMinutes,
            boolean phoneComingSoon) {}

    private static final ObjectMapper MAPPER = new ObjectMapper();
    /** Before ROOT: load() → validate() iterates PLAN_CODES. */
    private static final String[] PLAN_CODES = {"bronze", "silver", "gold", "platinum"};
    private static final JsonNode ROOT = load();

    private PublicPlanCatalog() {}

    private static JsonNode load() {
        try (InputStream in = open()) {
            JsonNode root = MAPPER.readTree(in);
            validate(root);
            return root;
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /** Cluster: PRICING_FILE=/etc/telemaco/pricing.json (ConfigMap). Test locali: classpath. */
    private static InputStream open() throws IOException {
        String env = System.getenv("PRICING_FILE");
        if (env != null && !env.isBlank()) {
            return Files.newInputStream(Path.of(env.trim()));
        }
        return new ClassPathResource("pricing.json").getInputStream();
    }

    static void validate(JsonNode root) {
        if (root == null || root.isMissingNode()) {
            throw new IllegalStateException("pricing.json: root missing");
        }
        JsonNode plans = root.path("plans");
        for (String profile : new String[] {"default", "publishing", "documents"}) {
            for (String code : PLAN_CODES) {
                requirePriced(plans.path(profile).path(code), profile + "." + code);
            }
        }
        JsonNode map = root.path("sectorProfile");
        if (map.isObject()) {
            map.fields().forEachRemaining(e -> {
                String profile = e.getValue().asText("");
                if (plans.path(profile).isMissingNode() || !plans.path(profile).isObject()) {
                    throw new IllegalStateException(
                            "pricing.json: sectorProfile " + e.getKey() + " → missing plans." + profile);
                }
            });
        }
        JsonNode cap = root.path("catalog").path("demoProductLimit");
        if (!cap.isInt() || cap.asInt() <= 0) {
            throw new IllegalStateException("pricing.json: catalog.demoProductLimit must be a positive integer");
        }
    }

    static void requirePriced(JsonNode plan, String where) {
        JsonNode price = plan == null ? null : plan.get("price");
        if (plan == null || plan.isMissingNode() || price == null || price.isMissingNode() || price.isNull()
                || !price.isNumber() || price.decimalValue().signum() <= 0) {
            throw new IllegalStateException("pricing.json: missing or invalid price at " + where);
        }
        requireIntOrNull(plan.get("messages"), where + ".messages");
        requireIntOrNull(plan.get("voiceMinutes"), where + ".voiceMinutes");
        requireIntOrNull(plan.get("aiProcessingMinutes"), where + ".aiProcessingMinutes");
    }

    /** Number (integer ≥ 0) or JSON null (unlimited). Strings like "1700" fail — asInt() would silently become 0. */
    static void requireIntOrNull(JsonNode n, String where) {
        if (n == null || n.isMissingNode()) {
            throw new IllegalStateException("pricing.json: missing " + where + " (integer or null required)");
        }
        if (n.isNull()) {
            return;
        }
        if (!n.isNumber() || n.decimalValue().signum() < 0
                || n.decimalValue().stripTrailingZeros().scale() > 0) {
            throw new IllegalStateException("pricing.json: " + where + " must be an integer or null");
        }
    }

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
        return tiersFor(profileFor(sector));
    }

    /** Listino da {@code sectorProfile} in pricing.json (unica fonte). */
    static String profileFor(String sector) {
        String s = normSector(sector);
        JsonNode mapped = ROOT.path("sectorProfile").path(s);
        if (mapped.isTextual()) {
            String p = mapped.asText("");
            if (!p.isBlank() && ROOT.path("plans").path(p).isObject()) {
                return p;
            }
        }
        return "default";
    }

    private static Tier[] tiersFor(String profile) {
        JsonNode plans = ROOT.path("plans").path(profile);
        JsonNode soon = ROOT.path("phoneCallSoon");
        Tier[] out = new Tier[PLAN_CODES.length];
        for (int i = 0; i < PLAN_CODES.length; i++) {
            String code = PLAN_CODES[i];
            JsonNode p = plans.path(code);
            requirePriced(p, profile + "." + code);
            boolean phoneSoon = false;
            if (soon.isArray()) {
                for (JsonNode n : soon) {
                    if (code.equals(n.asText())) {
                        phoneSoon = true;
                        break;
                    }
                }
            }
            out[i] = new Tier(
                    code,
                    p.path("price").decimalValue().setScale(2),
                    intOrNull(p.get("messages")),
                    intOrNull(p.get("voiceMinutes")),
                    intOrNull(p.get("aiProcessingMinutes")),
                    phoneSoon);
        }
        return out;
    }

    private static Integer intOrNull(JsonNode n) {
        if (n == null || n.isNull() || n.isMissingNode()) {
            return null;
        }
        return n.asInt();
    }

    public static int demoProductLimit() {
        return ROOT.path("catalog").path("demoProductLimit").asInt();
    }

    public static int monthlyEur(String planCode, String sector) {
        Tier t = tier(planCode, sector);
        if (t == null) {
            throw new IllegalStateException("pricing.json: missing plan " + planCode);
        }
        return t.monthlyEur().intValue();
    }

    public static Integer oneOffStandard(String sector, int index) {
        JsonNode n = oneOffNode(sector).path("standard");
        if (!n.isArray() || index < 0 || index >= n.size()) {
            throw new IllegalStateException("pricing.json: oneOff.standard missing for " + sector);
        }
        JsonNode cell = n.get(index);
        if (cell == null || cell.isNull() || cell.isMissingNode()) {
            return null;
        }
        if (!cell.isNumber()) {
            throw new IllegalStateException("pricing.json: oneOff.standard[" + index + "] not a number for " + sector);
        }
        return cell.intValue();
    }

    public static Integer oneOffCart(String sector) {
        JsonNode n = oneOffNode(sector).path("cartPrice");
        if (n.isMissingNode() || n.isNull()) {
            return null;
        }
        if (!n.isNumber()) {
            throw new IllegalStateException("pricing.json: oneOff.cartPrice not a number for " + sector);
        }
        return n.intValue();
    }

    private static JsonNode oneOffNode(String sector) {
        String key = oneOffKey(sector);
        JsonNode o = ROOT.path("oneOff").path(key);
        if (!o.isObject()) {
            throw new IllegalStateException("pricing.json: oneOff missing for " + key);
        }
        return o;
    }

    static String oneOffKey(String sector) {
        String s = normSector(sector);
        if ("legal".equals(s) || "accounting".equals(s) || "professionista".equals(s)) {
            return "medical";
        }
        if ("bnb".equals(s)) {
            return "hospitality";
        }
        if ("studio_documenti".equals(s) || "studio".equals(s) || "documenti".equals(s)) {
            return "documents";
        }
        return s;
    }

    public static int conversationCap(Integer messagesMonth) {
        if (messagesMonth == null || messagesMonth <= 0) {
            return 0;
        }
        float per = (float) ROOT.path("assumptions").path("messagesPerConversation").asDouble(3.5);
        return Math.max(1, Math.round(messagesMonth / per));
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
        if (t.aiProcessingMinutes() == null) {
            feat.put("ai_processing_minutes", -1);
        } else {
            feat.put("ai_processing_minutes", t.aiProcessingMinutes());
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
        return "publishing".equals(profileFor(sector));
    }

    static boolean isStudio(String sector) {
        return "documents".equals(profileFor(sector));
    }

    private static String normSector(String sector) {
        return sector == null ? "" : sector.trim().toLowerCase(Locale.ROOT).replace('-', '_');
    }
}
