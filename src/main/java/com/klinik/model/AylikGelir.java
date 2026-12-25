package com.klinik.model;

import java.math.BigDecimal;

/** fn_aylik_gelir fonksiyonunun bir satırı: yapılan tedavilerin tutarı ve tahsilat. */
public record AylikGelir(
        Integer ay,
        BigDecimal yapilan,
        BigDecimal tahsilat
) {
}
