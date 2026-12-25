package com.klinik.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Ağız içinin FDI düzeninde görünümü; hekimin hastaya baktığı gibi, hastanın sağı ekranın solundadır.
 * Satırlar: üst çene (18-11 | 21-28), varsa süt dişleri (55-51 | 61-65, 85-81 | 71-75), alt çene (48-41 | 31-38).
 */
public record DisSemasi(List<Satir> satirlar) {

    /** Şemadaki bir diş. Kaydı olmayan diş SAGLAM sayılır. */
    public record Dis(int no, String durum, boolean planli, String aciklama) {}

    /** Bir çene satırı: hastanın sağ ve sol yarısı. */
    public record Satir(String ad, List<Dis> sag, List<Dis> sol) {}

    public static DisSemasi olustur(List<DisDurumu> kayitlar) {
        Map<Integer, DisDurumu> m = kayitlar.stream().collect(Collectors.toMap(DisDurumu::disNo, Function.identity()));
        List<Satir> satirlar = new ArrayList<>();
        satirlar.add(new Satir("Üst çene", yarim(m, 1, 8, true), yarim(m, 2, 8, false)));
        if (m.keySet().stream().anyMatch(n -> n >= 50)) {
            satirlar.add(new Satir("Üst süt dişleri", yarim(m, 5, 5, true), yarim(m, 6, 5, false)));
            satirlar.add(new Satir("Alt süt dişleri", yarim(m, 8, 5, true), yarim(m, 7, 5, false)));
        }
        satirlar.add(new Satir("Alt çene", yarim(m, 4, 8, true), yarim(m, 3, 8, false)));
        return new DisSemasi(satirlar);
    }

    /** Bir çeyrek. Hastanın sağ yarısı (ters) dıştan içe, sol yarısı içten dışa dizilir. */
    private static List<Dis> yarim(Map<Integer, DisDurumu> m, int ceyrek, int adet, boolean ters) {
        return IntStream.rangeClosed(1, adet)
                .map(i -> ters ? adet + 1 - i : i)
                .mapToObj(i -> {
                    int no = ceyrek * 10 + i;
                    DisDurumu d = m.get(no);
                    return d == null ? new Dis(no, "SAGLAM", false, null) : new Dis(no, d.durum(), d.planli(), d.aciklama());
                }).toList();
    }
}
