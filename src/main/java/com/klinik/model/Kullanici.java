package com.klinik.model;

/** Kullanıcı hesabı (şifre özeti taşınmaz). */
public record Kullanici(
        Integer kullaniciId,
        String kullaniciAdi,
        String ad,
        String soyad,
        String eposta,
        String rol,
        String rolAdi,
        boolean aktif
) {
}
