package com.soa.hotel.journal;

import org.springframework.data.jpa.domain.Specification;

public final class JournalSpecifications {

    private JournalSpecifications() {
    }

    public static Specification<JournalErreur> avecCodeHttp(Integer codeHttp) {
        if (codeHttp == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("codeHttp"), codeHttp);
    }
}
