package com.klinik.model;

import java.math.BigDecimal;

/** fn_doktor_performansi fonksiyonunun bir satırı. */
public record DoktorPerformansi(
        String doktor,
        String brans,
        Long randevu,
        Long tamamlanan,
        Long gelmeyen,
        Long islem,
        BigDecimal yapilan
) {
}
