package com.klinik.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** v_fatura görünümünün bir satırı; tutarlar veritabanında hesaplanır. */
public record Fatura(
        Integer faturaId,
        Integer tedaviId,
        LocalDate tarih,
        LocalDate vade,
        BigDecimal indirimOrani,
        Integer hastaId,
        String hasta,
        String hastaTelefon,
        Integer doktorId,
        String doktor,
        BigDecimal araToplam,
        BigDecimal toplam,
        BigDecimal odenen,
        BigDecimal kalan,
        String durum
) {
}
