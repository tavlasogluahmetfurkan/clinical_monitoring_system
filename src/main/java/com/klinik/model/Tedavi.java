package com.klinik.model;

import java.time.LocalDateTime;

/** Tedavi kaydı; hasta ve doktor bilgisi randevudan gelir. */
public record Tedavi(
        Integer tedaviId,
        Integer randevuId,
        String tani,
        String notlar,
        LocalDateTime tarih,
        Integer hastaId,
        String hasta,
        Integer doktorId,
        String doktor,
        String brans,
        Integer faturaId
) {
}
