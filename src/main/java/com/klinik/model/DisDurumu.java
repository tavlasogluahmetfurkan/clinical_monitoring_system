package com.klinik.model;

/** v_dis_durumu görünümünün bir satırı. durum: SAGLAM, TEDAVILI, CEKILDI veya PROTEZ. */
public record DisDurumu(
        Integer hastaId,
        Integer disNo,
        String durum,
        boolean planli,
        String aciklama
) {
}
