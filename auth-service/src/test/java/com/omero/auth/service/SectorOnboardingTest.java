package com.omero.auth.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SectorOnboardingTest {

    @Test
    void medicalGetsArt9AndCalendarTeaser() {
        assertTrue(SectorOnboarding.needsArt9("medical", Map.of()));
        assertEquals("calendar_professional", SectorOnboarding.teaserAddon("medical").code());
        org.junit.jupiter.api.Assertions.assertNull(SectorOnboarding.teaserAddon("medical").priceEur());
        assertTrue(SectorOnboarding.contractPaths("medical", Map.of()).contains("/dpa#art9"));
        assertTrue(SectorOnboarding.contractPaths("medical", Map.of(
                "contractLanguage", "nl", "contractCountry", "BE")).contains("/dpa?lang=nl&country=BE#art9"));
    }

    @Test
    void hospitalityGetsIcalNotArt9() {
        assertEquals("booking_airbnb", SectorOnboarding.teaserAddon("hospitality").code());
        assertEquals(490, SectorOnboarding.teaserAddon("hospitality").priceEur());
        assertEquals(2, SectorOnboarding.contractPaths("hospitality", Map.of()).size());
    }

    @Test
    void publishingKeepsCatalogUrlAndShopAddon() {
        assertEquals("shop_integration", SectorOnboarding.teaserAddon("publishing").code());
        assertEquals(890, SectorOnboarding.teaserAddon("publishing").priceEur());
        String json = SectorOnboarding.toJson("publishing", Map.of(
                "catalogTitles", "lt100",
                "shopIntegration", "shopify",
                "catalogUrl", "https://editore.example/catalogo",
                "contactPhone", "+39 333 1234567",
                "isbnLookup", "yes"));
        assertTrue(json.contains("catalogUrl"));
        assertTrue(json.contains("contactPhone"));
        assertTrue(!json.contains("isbnLookup"));
        assertTrue(json.contains("https://"));
        String prefixed = SectorOnboarding.toJson("publishing", Map.of(
                "catalogTitles", "lt100",
                "shopIntegration", "none",
                "catalogUrl", "catalogo.editore.example"));
        assertTrue(prefixed.contains("https://catalogo.editore.example"));
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> SectorOnboarding.toJson("publishing", Map.of("catalogUrl", "nientehost")));
        for (String bad : List.of(
                "http://127.0.0.1/",
                "http://10.0.0.5/",
                "http://169.254.169.254/",
                "http://localhost/",
                "http://servizio.omero-ns.svc.cluster.local/",
                "http://intranet.local/",
                "http://127.1/",
                "http://0x7f.1/")) {
            org.junit.jupiter.api.Assertions.assertThrows(
                    IllegalArgumentException.class,
                    () -> SectorOnboarding.normalizeCatalogUrl(bad),
                    bad);
        }
    }

    @Test
    void sanitizeDropsUnknownKeys() {
        String json = SectorOnboarding.toJson("hospitality", Map.of(
                "address", "Via Roma 1",
                "secret", "nope"));
        assertTrue(json.contains("Via Roma 1"));
        assertTrue(!json.contains("secret"));
    }

    @Test
    void contractLocaleIsKeptEvenForSectorsWithoutFields() {
        Map<String, String> out = SectorOnboarding.sanitize("restaurant", Map.of(
                "contractCountry", "be", "contractLanguage", "NL", "contractAccepted", "yes",
                "contractVersion", "1.4", "junk", "x"));
        assertEquals("BE", out.get("contractCountry"));
        assertEquals("nl", out.get("contractLanguage"));
        assertEquals("yes", out.get("contractAccepted"));
        assertTrue(!out.containsKey("junk"));
    }

    @Test
    void invalidCountryLanguagePairIsRejected() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () ->
                SectorOnboarding.sanitize("publishing", Map.of("contractCountry", "IE", "contractLanguage", "nl")));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () ->
                SectorOnboarding.sanitize("publishing", Map.of("contractCountry", "FR", "contractLanguage", "fr")));
    }

    @Test
    void austriaWithGermanIsAccepted() {
        Map<String, String> out = SectorOnboarding.sanitize("publishing",
                Map.of("contractCountry", "at", "contractLanguage", "de"));
        assertEquals("AT", out.get("contractCountry"));
        assertEquals("de", out.get("contractLanguage"));
    }

    @Test
    void acceptanceOtherThanYesIsDropped() {
        Map<String, String> out = SectorOnboarding.sanitize("publishing", Map.of("contractAccepted", "true"));
        assertTrue(!out.containsKey("contractAccepted"));
    }

    @Test
    void requireAcceptedContractRejectsMissingOutdatedAndMismatch() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> SectorOnboarding.requireAcceptedContract(null));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> SectorOnboarding.requireAcceptedContract(Map.of("contractCountry", "IT", "contractLanguage", "it")));
        Map<String, String> old = Map.of(
                "contractCountry", "IT", "contractLanguage", "it",
                "contractAccepted", "yes", "contractVersion", "1.0");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> SectorOnboarding.requireAcceptedContract(old));
        Map<String, String> ok = Map.of(
                "contractCountry", "IT", "contractLanguage", "it",
                "contractAccepted", "yes", "contractVersion", "1.4");
        SectorOnboarding.requireAcceptedContract(ok);
    }

    @Test
    void invalidActivationAndBandAreRejected() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () ->
                SectorOnboarding.sanitize("publishing", Map.of("activationMode", "whatever")));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () ->
                SectorOnboarding.sanitize("ecommerce", Map.of("productRange", "huge")));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () ->
                SectorOnboarding.sanitize("publishing", Map.of("integrationTarget", "calendar")));
        assertEquals("read,sync", SectorOnboarding.sanitize("publishing", Map.of(
                "activationMode", "integration",
                "integrationJobs", "read, secret, SYNC")).get("integrationJobs"));
        Map<String, String> multi = SectorOnboarding.sanitize("publishing", Map.of(
                "activationMode", "integration",
                "integrationTarget", "crm,erp,other,calendar",
                "integrationAccess", "api",
                "shopHasApi", "unknown",
                "shopChatJobs", "catalog,cart,password",
                "bookshopPlatforms", "amazon,ibs",
                "bookshopChatJobs", "show_books,purchase_links"));
        assertEquals("crm,erp,other", multi.get("integrationTarget"));
        assertEquals("api", multi.get("integrationAccess"));
        assertEquals("unknown", multi.get("shopHasApi"));
        assertEquals("catalog,cart", multi.get("shopChatJobs"));
        assertEquals("amazon,ibs", multi.get("bookshopPlatforms"));
        assertEquals("show_books,purchase_links", multi.get("bookshopChatJobs"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () ->
                SectorOnboarding.sanitize("publishing", Map.of("integrationAccess", "ssh")));
        Map<String, String> robots = SectorOnboarding.sanitize("publishing", Map.of(
                "scrapeVerdict", "fallito",
                "scrapeReason", "robots_blocked",
                "catalogVerifyStatus", "robots_blocked",
                "onboardingStatus", "allowed_reprobe"));
        assertEquals("robots_blocked", robots.get("catalogVerifyStatus"));
        assertEquals("allowed_reprobe", robots.get("onboardingStatus"));
        assertEquals("robots_blocked", robots.get("scrapeReason"));
    }

    @Test
    void catalogTrialNeedsSuccessfulProbeRegardlessOfVertical() {
        assertFalse(SectorOnboarding.shouldOpenTrial("publishing", Map.of("activationMode", "standard")));
        assertFalse(SectorOnboarding.shouldOpenTrial("ecommerce", Map.of("activationMode", "standard")));
        assertTrue(SectorOnboarding.shouldOpenTrial("ecommerce", Map.of(
                "activationMode", "standard", "contractAccepted", "yes")));
        assertFalse(SectorOnboarding.shouldOpenTrial("publishing", Map.of("activationMode", "catalog")));
        assertFalse(SectorOnboarding.shouldOpenTrial("ecommerce", Map.of("activationMode", "catalog")));
        Map<String, String> spoof = Map.of(
                "activationMode", "catalog", "scrapeVerdict", "riuscito", "contractAccepted", "yes");
        assertFalse(SectorOnboarding.shouldOpenTrial("publishing", spoof));
        assertFalse(SectorOnboarding.shouldOpenTrial("ecommerce", spoof));
        assertFalse(SectorOnboarding.shouldOpenTrial("publishing", Map.of(
                "activationMode", "standard", "scrapeVerdict", "riuscito", "contractAccepted", "yes")));
        assertTrue(SectorOnboarding.shouldOpenTrial("publishing", spoof, true));
        assertTrue(SectorOnboarding.shouldOpenTrial("ecommerce", spoof, true));
        assertTrue(SectorOnboarding.shouldOpenTrial("publishing", Map.of(
                "activationMode", "standard", "scrapeVerdict", "riuscito", "contractAccepted", "yes"), true));
        assertFalse(SectorOnboarding.shouldOpenTrial("publishing", Map.of(
                "activationMode", "catalog", "scrapeVerdict", "parziale", "contractAccepted", "yes")));
        assertFalse(SectorOnboarding.shouldOpenTrial("ecommerce", Map.of("activationMode", "integration")));
        assertTrue(SectorOnboarding.shouldOpenTrial("medical", Map.of(
                "activationMode", "standard", "contractAccepted", "yes")));
    }

    @Test
    void nonPublicAddressCoversCgnatAndUniqueLocal() throws Exception {
        assertTrue(SectorOnboarding.nonPublicAddress(java.net.InetAddress.getByName("100.64.1.1")));
        assertTrue(SectorOnboarding.nonPublicAddress(java.net.InetAddress.getByName("fc00::1")));
        assertTrue(SectorOnboarding.nonPublicAddress(java.net.InetAddress.getByName("fd12:3456::1")));
        assertFalse(SectorOnboarding.nonPublicAddress(java.net.InetAddress.getByName("8.8.8.8")));
    }

    @Test
    void ecommerceSanitizeKeepsShopAndScrapeVerdict() {
        Map<String, String> clean = SectorOnboarding.sanitize("ecommerce", Map.of(
                "activationMode", "catalog",
                "purchaseMode", "in_chat",
                "shopIntegration", "shopify",
                "scrapeVerdict", "riuscito",
                "scrapeBooksFound", "24",
                "isbnLookup", "yes"));
        assertEquals("shopify", clean.get("shopIntegration"));
        assertEquals("riuscito", clean.get("scrapeVerdict"));
        assertEquals("24", clean.get("scrapeBooksFound"));
        assertFalse(clean.containsKey("isbnLookup"));
    }

    @Test
    void templateLocaleUsesCountryForNonItaly() {
        assertEquals("it", SectorOnboarding.contractTemplateLocale("IT", "it"));
        assertEquals("fr-BE", SectorOnboarding.contractTemplateLocale("BE", "fr"));
        assertEquals("nl-BE", SectorOnboarding.contractTemplateLocale("be", "NL"));
        assertEquals("en-IE", SectorOnboarding.contractTemplateLocale("IE", "en"));
        assertEquals("es-ES", SectorOnboarding.contractTemplateLocale("ES", "es"));
    }
}
