package com.omero.auth.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.omero.auth.plan.PublicPlanCatalog;

import java.net.IDN;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pre-contract list (Demo / Pro / one-off integrations) and sector fields at signup.
 * Public monthly prices: PublicPlanCatalog (29/59/149/349, messages+voice). Size bands
 * are one-off only. Stripe {@code stripe_price_id} is the charge until new Prices exist.
 */
public final class SectorOnboarding {

    public static final int DEMO_TRIAL_DAYS = 7;
    /** Silver listino generale (SectorPricingStep). Welcome mail uses Bronze via {@link #proMonthlyEur}. */
    public static final int PRO_MONTHLY_EUR = PublicPlanCatalog.monthlyEur("silver", "ecommerce");
    public static final int BRONZE_MONTHLY_EUR = PublicPlanCatalog.monthlyEur("bronze", "ecommerce");

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int MAX_VALUE = 400;

    /** Modalità di attivazione (contratto diretto): standard / integrazione / catalogo ed e-commerce. */
    private static final List<String> MODE_FIELDS = List.of(
            "activationMode", "integrationTarget", "integrationJobs", "purchaseMode");
    private static final Set<String> INTEGRATION_JOBS = Set.of(
            "read", "search", "update", "insert", "sync", "unknown");

    private static List<String> withModes(String... base) {
        List<String> all = new java.util.ArrayList<>(List.of(base));
        all.addAll(MODE_FIELDS);
        return List.copyOf(all);
    }

    /** Paese e lingua del Contratto diretto + accettazione (allineato a contractLocale.ts).
     * FR e DE restano fuori: gli schedule sono bozze non approvate. */
    private static final List<String> CONTRACT_FIELDS =
            List.of("contractCountry", "contractLanguage", "contractAccepted", "contractVersion");
    private static final Map<String, Set<String>> CONTRACT_COUNTRY_LANGS = Map.of(
            "IT", Set.of("it"),
            "BE", Set.of("fr", "nl"),
            "IE", Set.of("en"),
            "ES", Set.of("es"),
            "AT", Set.of("de"));

    public static final String CONTRACT_VERSION = "1.4";
    public static final String DPA_VERSION = "1.0";
    private static final Set<String> ACTIVATION_MODES = Set.of("standard", "integration", "catalog");
    private static final Set<String> PURCHASE_MODES = Set.of("link", "in_chat");
    private static final Set<String> INTEGRATION_TARGETS =
            Set.of("calendar", "crm", "products_db", "onprem_db", "erp", "proprietary_api", "other");
    private static final Set<String> SHOP_CHAT_JOBS =
            Set.of("catalog", "product_page", "cart", "stock_price", "orders");
    private static final Set<String> BOOKSHOP_PLATFORMS =
            Set.of("amazon", "ibs", "feltrinelli", "mondadori", "independent", "other");
    private static final Set<String> BOOKSHOP_CHAT_JOBS =
            Set.of("show_books", "redirect_shops", "purchase_links", "other");
    private static final Set<String> INTEGRATION_ACCESS =
            Set.of("api", "database", "files", "onprem_network", "unknown");
    private static final Set<String> YES_NO_UNKNOWN = Set.of("yes", "no", "unknown");
    private static final Set<String> SHOP_INTEGRATIONS =
            Set.of("shopify", "woocommerce", "magento", "other", "none");
    private static final Set<String> SIZE_BANDS = Set.of(
            "t1", "t2", "t3", "t4", "lt100", "100_1000", "1000_10000", "gt10000");
    private static final Set<String> SIZE_FIELDS = Set.of(
            "unitsCount", "fleetSize", "listingsCount", "productRange", "catalogTitles", "professionalCount");

    /** Esiti sonda + shop: publishing e ecommerce in modalità catalogo. */
    private static final List<String> CATALOG_PROBE_FIELDS = List.of(
            "shopIntegration", "catalogUrl", "contactPhone",
            "scrapeVerdict", "scrapeJobId", "requestVariant",
            "scrapeBooksFound", "scrapeBooksDeclared", "scrapeReason",
            "catalogVerifyStatus", "onboardingStatus",
            "shopHasApi", "shopChatJobs",
            "bookshopPlatforms", "bookshopLinks", "bookshopChatJobs",
            "integrationAccess", "integrationSoftwareName", "integrationSiteUrl", "integrationNotes");

    private static List<String> withCatalogProbe(String... base) {
        List<String> all = new java.util.ArrayList<>(List.of(base));
        all.addAll(CATALOG_PROBE_FIELDS);
        all.addAll(MODE_FIELDS);
        return List.copyOf(all);
    }

    private static final Map<String, List<String>> FIELDS = Map.of(
            "hospitality", withModes("unitsCount", "address", "checkInTime", "checkOutTime", "cancelPolicy"),
            "vehicle_rental", withModes("fleetSize", "vehicleTypes", "pickupSites", "licenseCheck", "insuranceCheck"),
            "real_estate", withModes("listingsCount", "agentCount", "listingType", "operatingAreas", "portals"),
            "ecommerce", withCatalogProbe("platform", "productRange", "carriers"),
            "publishing", withCatalogProbe("catalogTitles"),
            "medical", withModes("professionalCount", "specialization", "managementSoftware", "treatsHealthData"),
            "legal", withModes("professionType", "professionalCount", "defaultSlotMinutes"),
            "accounting", withModes("professionType", "professionalCount", "defaultSlotMinutes"),
            "restaurant", List.of());

    private SectorOnboarding() {}

    public static int proMonthlyEur(String vertical) {
        return BRONZE_MONTHLY_EUR;
    }

    public static String prezziHash(String vertical) {
        return switch (vertical == null ? "" : vertical) {
            case "medical" -> "medico";
            case "hospitality" -> "bnb";
            case "vehicle_rental" -> "rent";
            case "real_estate" -> "immobiliare";
            case "ecommerce" -> "ecomm";
            case "publishing" -> "editoria";
            case "legal" -> "avvocato";
            case "accounting" -> "commercialista";
            case "restaurant" -> "ristorazione";
            default -> "altro";
        };
    }

    public static Addon teaserAddon(String vertical) {
        String v = vertical == null ? "" : vertical;
        return switch (v) {
            case "real_estate" -> new Addon("calendar_agency", PublicPlanCatalog.oneOffStandard(v, 1));
            case "vehicle_rental" -> new Addon("calendar_rent", PublicPlanCatalog.oneOffStandard(v, 1));
            case "hospitality" -> new Addon("booking_airbnb", PublicPlanCatalog.oneOffStandard(v, 1));
            case "ecommerce", "publishing" -> new Addon("shop_integration", PublicPlanCatalog.oneOffCart(v));
            case "medical" -> new Addon("calendar_professional", null);
            default -> null;
        };
    }

    public static List<String> contractPaths(String vertical, Map<String, String> profile) {
        String q = "";
        if (profile != null && profile.containsKey("contractLanguage") && profile.containsKey("contractCountry")) {
            q = "?lang=" + profile.get("contractLanguage") + "&country=" + profile.get("contractCountry");
        }
        List<String> paths = new java.util.ArrayList<>();
        paths.add("/terms" + q);
        paths.add("/dpa" + q);
        if (needsArt9(vertical, profile)) {
            paths.add("/dpa" + q + "#art9");
        }
        return List.copyOf(paths);
    }

    /** it per l'Italia; lingua-PAESE per gli altri (fr-BE, en-IE). */
    public static String contractTemplateLocale(String country, String language) {
        String c = country == null ? "" : country.trim().toUpperCase(Locale.ROOT);
        String lang = language == null ? "" : language.trim().toLowerCase(Locale.ROOT);
        if ("IT".equals(c)) {
            return "it";
        }
        if (c.isEmpty() || lang.isEmpty()) {
            return lang.isEmpty() ? "it" : lang;
        }
        return lang + "-" + c;
    }

    public static boolean needsArt9(String vertical, Map<String, String> profile) {
        if ("medical".equals(vertical)) {
            return true;
        }
        if (profile == null) {
            return false;
        }
        return "yes".equalsIgnoreCase(profile.getOrDefault("treatsHealthData", ""));
    }

    public static String withPlanIntent(String json, String planIntent) {
        String p = planIntent == null ? "" : planIntent.trim().toLowerCase(Locale.ROOT);
        if (!Set.of("bronze", "silver", "gold", "platinum").contains(p)) {
            return json;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = json == null || json.isBlank()
                    ? new LinkedHashMap<>()
                    : JSON.readValue(json, Map.class);
            m.put("planIntent", p);
            return JSON.writeValueAsString(m);
        } catch (JsonProcessingException e) {
            return json;
        }
    }

    public static String toJson(String vertical, Map<String, String> raw) {
        Map<String, String> clean = sanitize(vertical, raw);
        try {
            return JSON.writeValueAsString(clean);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid onboarding profile");
        }
    }

    /**
     * Prova 7 giorni: integrazione mai. Catalogo (editoria e ecommerce) solo con
     * sonda verificata dal backend (job), non con {@code scrapeVerdict} del client.
     * Casa editrice in standard: stessa sonda. Altri settori: standard senza scraping.
     */
    public static boolean shouldOpenTrial(String vertical, Map<String, String> profile) {
        return shouldOpenTrial(vertical, profile, false);
    }

    public static boolean shouldOpenTrial(
            String vertical, Map<String, String> profile, boolean catalogProbeVerified) {
        if (profile == null || !"yes".equals(profile.get("contractAccepted"))) {
            return false;
        }
        String mode = profile.getOrDefault("activationMode", "");
        if ("integration".equals(mode)) {
            return false;
        }
        if (catalogProbeRequired(vertical, profile)) {
            return catalogProbeVerified;
        }
        return true;
    }

    public static boolean catalogProbeRequired(String vertical, Map<String, String> profile) {
        if (profile == null) {
            return false;
        }
        String mode = profile.getOrDefault("activationMode", "");
        if ("integration".equals(mode)) {
            return false;
        }
        return "catalog".equals(mode)
                || ("publishing".equals(vertical) && "standard".equals(mode));
    }

    public static Map<String, String> sanitize(String vertical, Map<String, String> raw) {
        Map<String, String> out = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        Set<String> allowed = new java.util.HashSet<>(FIELDS.getOrDefault(vertical, List.of()));
        allowed.addAll(CONTRACT_FIELDS);
        for (Map.Entry<String, String> e : raw.entrySet()) {
            if (e.getKey() == null || !allowed.contains(e.getKey())) {
                continue;
            }
            String v = e.getValue() == null ? "" : e.getValue().trim();
            if (v.isEmpty()) {
                continue;
            }
            if ("contractCountry".equals(e.getKey())) {
                v = v.toUpperCase(Locale.ROOT);
                if (!CONTRACT_COUNTRY_LANGS.containsKey(v)) {
                    throw new IllegalArgumentException("Invalid contract country");
                }
            }
            if ("contractLanguage".equals(e.getKey())) {
                v = v.toLowerCase(Locale.ROOT);
            }
            if ("contractAccepted".equals(e.getKey()) && !"yes".equals(v)) {
                continue;
            }
            if ("activationMode".equals(e.getKey()) && !ACTIVATION_MODES.contains(v)) {
                throw new IllegalArgumentException("Invalid activation mode");
            }
            if ("purchaseMode".equals(e.getKey()) && !PURCHASE_MODES.contains(v)) {
                throw new IllegalArgumentException("Invalid purchase mode");
            }
            if ("integrationTarget".equals(e.getKey())) {
                java.util.Set<String> okTargets = new java.util.HashSet<>(INTEGRATION_TARGETS);
                if ("publishing".equals(vertical)) {
                    okTargets.remove("calendar");
                }
                v = sanitizeCsv(v, okTargets);
                if (v.isEmpty()) {
                    throw new IllegalArgumentException("Invalid integration target");
                }
            }
            if ("shopIntegration".equals(e.getKey()) && !SHOP_INTEGRATIONS.contains(v.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Invalid shop integration");
            }
            if ("integrationJobs".equals(e.getKey())) {
                v = sanitizeCsv(v, INTEGRATION_JOBS);
                if (v.isEmpty()) {
                    continue;
                }
            }
            if ("shopChatJobs".equals(e.getKey())) {
                v = sanitizeCsv(v, SHOP_CHAT_JOBS);
                if (v.isEmpty()) {
                    continue;
                }
            }
            if ("bookshopPlatforms".equals(e.getKey())) {
                v = sanitizeCsv(v, BOOKSHOP_PLATFORMS);
                if (v.isEmpty()) {
                    continue;
                }
            }
            if ("bookshopChatJobs".equals(e.getKey())) {
                v = sanitizeCsv(v, BOOKSHOP_CHAT_JOBS);
                if (v.isEmpty()) {
                    continue;
                }
            }
            if ("shopHasApi".equals(e.getKey())) {
                v = v.toLowerCase(Locale.ROOT);
                if (!YES_NO_UNKNOWN.contains(v)) {
                    throw new IllegalArgumentException("Invalid shop API flag");
                }
            }
            if ("integrationAccess".equals(e.getKey())) {
                v = v.toLowerCase(Locale.ROOT);
                if (!INTEGRATION_ACCESS.contains(v)) {
                    throw new IllegalArgumentException("Invalid integration access");
                }
            }
            if (SIZE_FIELDS.contains(e.getKey()) && !SIZE_BANDS.contains(v.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Invalid size band");
            }
            if ("catalogUrl".equals(e.getKey()) || "integrationSiteUrl".equals(e.getKey())) {
                v = normalizeCatalogUrl(v);
            }
            if ("scrapeJobId".equals(e.getKey())) {
                v = v.trim().toLowerCase(Locale.ROOT);
                if (!v.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
                    continue;
                }
            }
            if ("scrapeVerdict".equals(e.getKey())) {
                v = v.toLowerCase(Locale.ROOT);
                if (!Set.of("riuscito", "parziale", "fallito").contains(v)) {
                    continue;
                }
            }
            if ("scrapeBooksFound".equals(e.getKey()) || "scrapeBooksDeclared".equals(e.getKey())) {
                if (!v.matches("\\d{1,7}")) {
                    continue;
                }
            }
            if ("scrapeReason".equals(e.getKey())) {
                v = v.toLowerCase(Locale.ROOT);
                if (!Set.of("robots_blocked", "robots_unavailable", "js_catalog", "no_books", "not_books", "timeout", "unreachable").contains(v)) {
                    continue;
                }
            }
            if ("catalogVerifyStatus".equals(e.getKey())) {
                v = v.toLowerCase(Locale.ROOT);
                if (!Set.of("robots_blocked", "ok", "partial", "failed").contains(v)) {
                    continue;
                }
            }
            if ("onboardingStatus".equals(e.getKey())) {
                v = v.toLowerCase(Locale.ROOT);
                if (!Set.of("allowed_reprobe", "trial_ready").contains(v)) {
                    continue;
                }
            }
            if (v.length() > MAX_VALUE) {
                v = v.substring(0, MAX_VALUE);
            }
            out.put(e.getKey(), v);
        }
        String country = out.get("contractCountry");
        String lang = out.get("contractLanguage");
        if (country != null || lang != null) {
            if (country == null || lang == null
                    || !CONTRACT_COUNTRY_LANGS.getOrDefault(country, Set.of()).contains(lang)) {
                throw new IllegalArgumentException("Invalid contract language");
            }
        }
        return out;
    }

    public static void requireAcceptedContract(Map<String, String> profile) {
        if (profile == null
                || !"yes".equals(profile.get("contractAccepted"))
                || profile.get("contractCountry") == null
                || profile.get("contractLanguage") == null) {
            throw new IllegalArgumentException("Contract must be accepted");
        }
        if (!CONTRACT_VERSION.equals(profile.get("contractVersion"))) {
            throw new IllegalArgumentException("Contract version outdated");
        }
    }

    /** Trial catalogue URL: public hostname only (no IP, localhost, or cluster suffixes). */
    public static String normalizeCatalogUrl(String raw) {
        String v = raw == null ? "" : raw.trim();
        if (v.isEmpty() || !v.contains(".")) {
            throw new IllegalArgumentException("Invalid catalog URL");
        }
        if (!v.regionMatches(true, 0, "http://", 0, 7)
                && !v.regionMatches(true, 0, "https://", 0, 8)) {
            v = "https://" + v;
        }
        try {
            URI uri = URI.create(v);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                throw new IllegalArgumentException("Invalid catalog URL");
            }
            if (uri.getUserInfo() != null) {
                throw new IllegalArgumentException("Invalid catalog URL");
            }
            String host = uri.getHost();
            if (host == null && uri.getRawAuthority() != null) {
                String auth = uri.getRawAuthority();
                int colon = auth.lastIndexOf(':');
                host = colon > 0 && auth.indexOf(']') < 0 ? auth.substring(0, colon) : auth;
            }
            if (host == null || host.isBlank()) {
                throw new IllegalArgumentException("Invalid catalog URL");
            }
            String ascii = IDN.toASCII(host).toLowerCase(Locale.ROOT);
            if (ascii.startsWith("www.")) {
                ascii = ascii.substring(4);
            }
            if (blockedCatalogHost(ascii)) {
                throw new IllegalArgumentException("Invalid catalog URL");
            }
            try {
                for (InetAddress addr : InetAddress.getAllByName(ascii)) {
                    if (nonPublicAddress(addr)) {
                        throw new IllegalArgumentException("Invalid catalog URL");
                    }
                }
            } catch (UnknownHostException ignored) {
                // hostname non risolvibile qui: restano i controlli sul nome
            }
            return uri.toString();
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid catalog URL");
        }
    }

    static boolean blockedCatalogHost(String host) {
        if (host == null || host.isEmpty() || "localhost".equals(host)) {
            return true;
        }
        if (!host.contains(".") || host.startsWith(".") || host.endsWith(".")) {
            return true;
        }
        if (host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".svc")
                || host.endsWith(".localhost") || host.contains(".svc.")) {
            return true;
        }
        if (host.contains(":")) {
            return true;
        }
        if (host.matches("\\d{1,3}(\\.\\d{1,3}){1,3}")) {
            return true;
        }
        if (host.matches("(?i)0x[0-9a-f]+(\\.(0x[0-9a-f]+|\\d{1,3}))+")) {
            return true;
        }
        try {
            InetAddress addr = InetAddress.getByName(host);
            if (addr.getHostAddress().equals(host) || nonPublicAddress(addr)) {
                return true;
            }
        } catch (UnknownHostException ignored) {
            return false;
        }
        return false;
    }

    /**
     * Filtro sul nome al sanitize: non è SSRF (DNS rebinding aggirabile).
     * Il blocco che conta è {@code _assert_public_host} al download nella sonda.
     */
    static boolean nonPublicAddress(InetAddress addr) {
        if (addr.isAnyLocalAddress()
                || addr.isLoopbackAddress()
                || addr.isLinkLocalAddress()
                || addr.isSiteLocalAddress()
                || addr.isMulticastAddress()) {
            return true;
        }
        byte[] b = addr.getAddress();
        if (b.length == 4) {
            int a = b[0] & 0xff;
            int c = b[1] & 0xff;
            return a == 100 && c >= 64 && c <= 127;
        }
        if (b.length == 16) {
            return (b[0] & 0xfe) == 0xfc;
        }
        return false;
    }

    /** Comma-separated job codes from the integration questionnaire. No credentials. */
    static String sanitizeJobs(String raw) {
        return sanitizeCsv(raw, INTEGRATION_JOBS);
    }

    static String sanitizeCsv(String raw, Set<String> allowed) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (String part : raw.toLowerCase(Locale.ROOT).split("[,;\\s]+")) {
            if (allowed.contains(part)) {
                out.add(part);
            }
        }
        return String.join(",", out);
    }

    public static String sectorLabel(String vertical, Locale locale) {
        String lang = locale == null ? "en" : locale.getLanguage();
        boolean it = "it".equals(lang);
        return switch (vertical == null ? "" : vertical) {
            case "medical" -> it ? "Studio medico" : "Medical practice";
            case "hospitality" -> it ? "B&B / Ospitalità" : "B&B / Hospitality";
            case "vehicle_rental" -> it ? "Noleggio auto e van" : "Car & van rental";
            case "real_estate" -> it ? "Agenzia immobiliare" : "Real estate agency";
            case "ecommerce" -> "E-commerce";
            case "publishing" -> it ? "Casa editrice" : "Publishing house";
            case "accounting" -> it ? "Commercialista" : "Accountant";
            case "legal" -> it ? "Avvocato / Studio legale" : "Lawyer / Law firm";
            case "restaurant" -> it ? "Ristorazione" : "Restaurant";
            default -> vertical == null ? "" : vertical;
        };
    }

    public record Addon(String code, Integer priceEur) {}
}
