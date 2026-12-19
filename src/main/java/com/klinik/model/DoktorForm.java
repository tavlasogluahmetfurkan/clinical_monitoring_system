package com.klinik.model;

import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DoktorForm extends KullaniciForm {

    @NotNull(message = "Branş seçin")
    private Integer bransId;

    @NotNull(message = "Unvan seçin") @Size(max = 30, message = "En fazla 30 karakter")
    private String unvan;

    @Pattern(regexp = "0\\d{10}", message = "Telefonu 0 ile başlayan 11 rakam olarak girin")
    private String telefon;

    @Size(max = 10, message = "En fazla 10 karakter")
    private String oda;

    public static DoktorForm of(Doktor d) {
        DoktorForm f = new DoktorForm();
        f.setId(d.doktorId());
        f.setKullaniciAdi(d.kullaniciAdi());
        f.setAd(d.ad());
        f.setSoyad(d.soyad());
        f.setEposta(d.eposta());
        f.setAktif(d.aktif());
        f.bransId = d.bransId();
        f.unvan = d.unvan();
        f.telefon = d.telefon();
        f.oda = d.oda();
        return f;
    }
}
