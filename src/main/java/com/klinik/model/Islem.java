package com.klinik.model;

import java.math.BigDecimal;

/** Fiyat listesindeki işlem. */
public record Islem(
        Integer islemId,
        String ad,
        Integer bransId,
        String brans,
        BigDecimal ucret,
        boolean aktif
) {
}
