package com.klinik.model;

import java.math.BigDecimal;

/** Tedavi türü: fiyat listesindeki işlem. disKurali: YOK, DIS, CEKIM veya EKSIK. */
public record Islem(
        Integer islemId,
        String ad,
        Integer bransId,
        String brans,
        BigDecimal ucret,
        Integer sureDk,
        String disKurali,
        String aciklama,
        boolean aktif
) {
    public boolean disGerekir() { return !"YOK".equals(disKurali); }
}
