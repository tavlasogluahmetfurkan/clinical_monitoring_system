package com.klinik.model;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.Locale;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

/** Hastanın kendi hesabını oluşturduğu form. Kimlik, klinikteki kayıtla karşılaştırılır. */
@Data
public class KayitForm {
    @NotNull(message = "T.C. kimlik numaranızı girin")
    @Pattern(regexp = "[1-9][0-9]{10}", message = "11 haneli olmalı ve 0 ile başlamamalı")
    private String tcNo;

    @NotNull(message = "Doğum tarihinizi girin")
    @Past(message = "Doğum tarihi bugünden önce olmalı")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dogumTarihi;

    @NotNull(message = "Bir kullanıcı adı seçin")
    @Pattern(regexp = "[a-z0-9._-]{3,50}", message = "3-50 karakter; küçük harf (a-z), rakam, nokta, tire kullanın")
    private String kullaniciAdi;

    @NotNull(message = "Bir şifre belirleyin")
    @Size(min = 8, max = 72, message = "Şifre en az 8 karakter olmalı")
    private String sifre;

    private String sifreTekrar;

    /** Giriş ekranındaki gibi: "Ahmet" veya "AHMET" yazılsa da "ahmet" olarak kaydedilir. */
    public void setKullaniciAdi(String ad) {
        this.kullaniciAdi = ad == null ? null : ad.replace('İ', 'i').replace('ı', 'i').toLowerCase(Locale.ROOT);
    }
}
