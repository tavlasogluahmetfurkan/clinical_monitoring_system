package com.klinik.model;

import java.time.LocalDateTime;

/** Denetim günlüğünün bir satırı. */
public record GunlukKaydi(
        Long gunlukId,
        String tablo,
        String islem,
        Integer kayitId,
        String ayrinti,
        String kullaniciAdi,
        LocalDateTime zaman
) {
}
