package com.klinik.model;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

@Data
public class HastaForm {
    private Integer hastaId;

    @NotNull(message = "T.C. kimlik numarasını girin")
    @Pattern(regexp = "\\d{11}", message = "T.C. kimlik numarası 11 rakam olmalı")
    private String tcNo;

    @NotNull(message = "Adı girin") @Size(max = 50, message = "En fazla 50 karakter")
    private String ad;

    @NotNull(message = "Soyadı girin") @Size(max = 50, message = "En fazla 50 karakter")
    private String soyad;

    @NotNull(message = "Doğum tarihini girin")
    @PastOrPresent(message = "Doğum tarihi bugünden ileri olamaz")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dogumTarihi;

    @NotNull(message = "Cinsiyet seçin") @Pattern(regexp = "[KE]", message = "Cinsiyet seçin")
    private String cinsiyet;

    @NotNull(message = "Telefonu girin")
    @Pattern(regexp = "0\\d{10}", message = "Telefonu 0 ile başlayan 11 rakam olarak girin")
    private String telefon;

    @Email(message = "E-posta adresi geçerli değil") @Size(max = 120, message = "En fazla 120 karakter")
    private String eposta;

    @Size(max = 250, message = "En fazla 250 karakter")
    private String adres;

    private Integer ilPlaka;
    private String kanGrubu;

    @Size(max = 1000, message = "En fazla 1000 karakter")
    private String tibbiNotlar;

    private List<Integer> alerjiler = new ArrayList<>();
    private boolean aktif = true;

    public static HastaForm of(Hasta h, List<Integer> alerjiler) {
        HastaForm f = new HastaForm();
        f.hastaId = h.hastaId();
        f.tcNo = h.tcNo();
        f.ad = h.ad();
        f.soyad = h.soyad();
        f.dogumTarihi = h.dogumTarihi();
        f.cinsiyet = h.cinsiyet();
        f.telefon = h.telefon();
        f.eposta = h.eposta();
        f.adres = h.adres();
        f.ilPlaka = h.ilPlaka();
        f.kanGrubu = h.kanGrubu();
        f.tibbiNotlar = h.tibbiNotlar();
        f.alerjiler = alerjiler;
        f.aktif = h.aktif();
        return f;
    }
}
