package com.klinik.model;

import java.util.List;

/** Listelerin bir sayfası. Sonraki sayfa olup olmadığı bir fazla satır okunarak anlaşılır. */
public record Sayfa<T>(List<T> icerik, int no, boolean sonrakiVar) {

    public static final int BOYUT = 25;

    /** @param satirlar en fazla BOYUT + 1 satır */
    public static <T> Sayfa<T> olustur(List<T> satirlar, int no) {
        boolean sonraki = satirlar.size() > BOYUT;
        return new Sayfa<>(sonraki ? satirlar.subList(0, BOYUT) : satirlar, no, sonraki);
    }

    public static int atla(int no) {
        return Math.max(no, 0) * BOYUT;
    }
}
