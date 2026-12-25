package com.klinik.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** v_tedavi görünümünün bir satırı: plandaki bir iş (bir dişe bir işlem). */
public record Tedavi(
        Integer tedaviId,
        Integer planId,
        Integer hastaId,
        String tani,
        String planDurumu,
        Integer planDoktorId,
        Integer islemId,
        String islem,
        String disKurali,
        Integer disNo,
        BigDecimal ucret,
        String durum,
        Integer randevuId,
        LocalDateTime yapilmaTarihi,
        Integer yapanDoktorId,
        String yapanDoktor
) {
    public boolean planlandi() { return "PLANLANDI".equals(durum); }

    public boolean yapildi() { return "YAPILDI".equals(durum); }
}
