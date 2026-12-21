package com.omero.auth.service;

import com.omero.auth.plan.PublicPlanCatalog;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;

/** Demo: 200 prodotti. Piani a pagamento: nessun tetto catalogo (il piano è msg/voce). */
@Service
public class ScrapingQuotaService {

    public static final int BRONZE_PRODUCT_LIMIT = PublicPlanCatalog.demoProductLimit();

    public int productLimit(String planCode) {
        String code = planCode == null ? "demo" : planCode.trim().toLowerCase(Locale.ROOT);
        if ("bronze".equals(code) || "silver".equals(code) || "gold".equals(code) || "platinum".equals(code)) {
            return Integer.MAX_VALUE;
        }
        return BRONZE_PRODUCT_LIMIT;
    }

    public boolean canScrape(String planCode) {
        return true;
    }

    public Map<String, Object> authorize(String planCode) {
        int limit = productLimit(planCode);
        return Map.of(
                "allowed", canScrape(planCode),
                "product_limit", limit == Integer.MAX_VALUE ? 0 : limit,
                "unlimited", limit == Integer.MAX_VALUE
        );
    }

    public boolean needsSilverUpsell(String planCode, int productsFound) {
        return productLimit(planCode) != Integer.MAX_VALUE && productsFound > BRONZE_PRODUCT_LIMIT;
    }
}
