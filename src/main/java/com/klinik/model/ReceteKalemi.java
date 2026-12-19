package com.klinik.model;

/** Reçetedeki bir ilaç. */
public record ReceteKalemi(
        Integer ilacId,
        String ilac,
        String doz,
        String kullanim,
        Integer gun
) {
}
