package com.klinik.model;

import jakarta.validation.constraints.*;
import lombok.Data;

/** Yönetici ve sekreter hesapları. DoktorForm bu alanların üzerine ekleme yapar. */
@Data
public class KullaniciForm {
    private Integer id;

    @NotNull(message = "Kullanıcı adını girin")
    @Pattern(regexp = "[a-z0-9._-]{3,50}", message = "3-50 karakter; küçük harf (a-z), rakam, nokta, tire kullanın")
    private String kullaniciAdi;

    @Size(min = 8, max = 72, message = "Şifre en az 8 karakter olmalı")
    private String sifre;

    @NotNull(message = "Adı girin") @Size(max = 50, message = "En fazla 50 karakter")
    private String ad;

    @NotNull(message = "Soyadı girin") @Size(max = 50, message = "En fazla 50 karakter")
    private String soyad;

    @Email(message = "E-posta adresi geçerli değil") @Size(max = 120, message = "En fazla 120 karakter")
    private String eposta;

    private String rol = "SEKRETER";
    private boolean aktif = true;

    public static KullaniciForm of(Kullanici k) {
        KullaniciForm f = new KullaniciForm();
        f.id = k.kullaniciId();
        f.kullaniciAdi = k.kullaniciAdi();
        f.ad = k.ad();
        f.soyad = k.soyad();
        f.eposta = k.eposta();
        f.rol = k.rol();
        f.aktif = k.aktif();
        return f;
    }
}
