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
        Integer tedaviId
) {
    public boolean planlandi() { return "PLANLANDI".equals(durum); }
}
