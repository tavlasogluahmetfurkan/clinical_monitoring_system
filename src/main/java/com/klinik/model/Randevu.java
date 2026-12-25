package com.klinik.model;

import java.time.LocalDateTime;

/** v_randevu görünümünün bir satırı. */
public record Randevu(
        Integer randevuId,
        Integer hastaId,
        String hasta,
        String hastaTelefon,
        Integer doktorId,
        String doktor,
        String brans,
        String oda,
        LocalDateTime baslangic,
        LocalDateTime bitis,
        Integer sureDk,
        String durum,
        String sikayet,
        String notlar,
        Integer islemSayisi
) {
    public boolean planlandi() { return "PLANLANDI".equals(durum); }

    /** Hekimin seans ekranı açılabilir mi: açık veya kapatılmış seans. */
    public boolean seansVar() { return planlandi() || "TAMAMLANDI".equals(durum); }

    /** Hasta, en az iki saat kalmış planlı randevusunu kendisi iptal edebilir (kural sp_hasta_randevu_iptal'de). */
    public boolean hastaIptalEdebilir() {
        return planlandi() && baslangic.isAfter(java.time.LocalDateTime.now().plusHours(2));
    }
}
