package com.soa.hotel.chambre;

import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;

public final class ChambreSpecifications {

    private ChambreSpecifications() {
    }

    public static Specification<Chambre> avecType(TypeChambre type) {
        if (type == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("typeChambre"), type);
    }

    public static Specification<Chambre> avecPrixMax(BigDecimal prixMax) {
        if (prixMax == null) {
            return null;
        }
        return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("prixNuit"), prixMax);
    }
}
