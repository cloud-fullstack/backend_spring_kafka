package com.omero.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Data
@Entity
@Table(name = "subscription_plans")
public class SubscriptionPlan {
    @Id
    private UUID id;
    private String code;
    private String name;
    private BigDecimal price;

    @Column(name = "sort_order")
    private Integer sortOrder;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> features;

    @Column(name = "lemon_variant_id", unique = true)
    private String lemonVariantId;

    @Column(name = "stripe_price_id", unique = true)
    private String stripePriceId;

    @Column(name = "reseller_commission_percent")
    private BigDecimal resellerCommissionPercent;

    public String featureStatus() {
        if (features == null || features.get("status") == null) {
            return "";
        }
        return features.get("status").toString();
    }

    public boolean catalogAvailable() {
        return "available".equalsIgnoreCase(featureStatus());
    }

    public boolean isAddon() {
        if (features == null || features.get("kind") == null) {
            return false;
        }
        return "addon".equalsIgnoreCase(features.get("kind").toString());
    }

    public boolean isOneOff() {
        if (features == null || features.get("billing") == null) {
            return false;
        }
        return "one_off".equalsIgnoreCase(features.get("billing").toString());
    }

    /** Price ID attuale o quelli in features.stripe_price_ids_legacy (abbonati pre-listino). */
    public boolean matchesStripePriceId(String priceId) {
        if (priceId == null || priceId.isBlank()) {
            return false;
        }
        if (priceId.equals(stripePriceId)) {
            return true;
        }
        if (features == null) {
            return false;
        }
        Object raw = features.get("stripe_price_ids_legacy");
        if (!(raw instanceof java.util.Collection<?> col)) {
            return false;
        }
        for (Object o : col) {
            if (o != null && priceId.equals(o.toString())) {
                return true;
            }
        }
        return false;
    }

    public java.util.List<String> requirementCodes() {
        if (features == null || features.get("requires") == null) {
            return java.util.List.of();
        }
        Object raw = features.get("requires");
        if (!(raw instanceof java.util.Collection<?> col)) {
            return java.util.List.of();
        }
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Object o : col) {
            if (o != null && !o.toString().isBlank()) {
                out.add(o.toString().trim().toLowerCase());
            }
        }
        return out;
    }
}
