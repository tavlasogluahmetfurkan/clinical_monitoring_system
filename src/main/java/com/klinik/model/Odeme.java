package com.klinik.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Bir tedavi planına alınan ödeme. */
public record Odeme(
        Integer odemeId,
        BigDecimal tutar,
        String yontem,
        LocalDateTime tarih,
        String aciklama,
        String alan
) {
}
