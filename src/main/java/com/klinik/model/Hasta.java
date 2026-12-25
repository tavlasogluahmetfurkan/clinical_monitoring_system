package com.klinik.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** v_hasta görünümünün bir satırı. */
public record Hasta(
        Integer hastaId,
        String tcNo,
        String ad,
        String soyad,
        LocalDate dogumTarihi,
        Integer yas,
        String cinsiyet,
        String telefon,
        String eposta,
        String adres,
        Integer ilPlaka,
        String il,
        String kanGrubu,
        String tibbiNotlar,
        boolean aktif,
        LocalDateTime kayitTarihi,
        BigDecimal borc
) {
    public String tamAd() { return ad + " " + soyad; }
}
