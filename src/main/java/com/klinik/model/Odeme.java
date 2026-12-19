package com.klinik.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Bir faturaya alınan ödeme. */
public record Odeme(
        Integer odemeId,
        BigDecimal tutar,
        String yontem,
        LocalDateTime tarih,
        String aciklama,
        String alan
) {
}
