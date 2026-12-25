package com.klinik.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * v_plan görünümünün bir satırı; tutarlar veritabanında hesaplanır.
 * toplam: planın indirimli tutarı, yapilan: yapılmış işlerin tutarı,
 * kalan: toplam - ödenen, borc: yapılmış ama ödenmemiş tutar.
 */
public record Plan(
        Integer planId,
        Integer hastaId,
        String hasta,
        String hastaTelefon,
        Integer doktorId,
        String doktor,
        String brans,
        String tani,
        String notlar,
        String durum,
        LocalDate baslangic,
        LocalDate bitis,
        BigDecimal indirimOrani,
        Integer kalemSayisi,
        Integer yapilanKalem,
        BigDecimal araToplam,
        BigDecimal toplam,
        BigDecimal yapilan,
        BigDecimal odenen,
        BigDecimal kalan,
        BigDecimal borc,
        String odemeDurumu
) {
    public boolean teklif() { return "TEKLIF".equals(durum); }

    /** Kalem eklenip çıkarılabilir mi */
    public boolean acik() { return "TEKLIF".equals(durum) || "ONAYLANDI".equals(durum); }

    /** Ödeme alınabilir mi (kural trg_odeme_kontrol'de) */
    public boolean odemeAlinir() {
        return ("ONAYLANDI".equals(durum) || "TAMAMLANDI".equals(durum)) && kalan.signum() > 0;
    }

    /** Yapılan iş oranı, yüzde */
    public int ilerleme() {
        return kalemSayisi == 0 ? 0 : yapilanKalem * 100 / kalemSayisi;
    }
}
