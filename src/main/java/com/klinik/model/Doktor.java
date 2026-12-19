package com.klinik.model;

/** v_doktor görünümünün bir satırı. */
public record Doktor(
        Integer doktorId,
        Integer kullaniciId,
        String kullaniciAdi,
        String ad,
        String soyad,
        String tamAd,
        String eposta,
        String unvan,
        String telefon,
        String oda,
        Integer bransId,
        String brans,
        boolean aktif
) {
}
