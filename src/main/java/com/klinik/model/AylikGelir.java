package com.klinik.model;

import java.math.BigDecimal;

/** fn_aylik_gelir fonksiyonunun bir satırı. */
public record AylikGelir(
        Integer ay,
        BigDecimal faturalanan,
        BigDecimal tahsilat
) {
}
