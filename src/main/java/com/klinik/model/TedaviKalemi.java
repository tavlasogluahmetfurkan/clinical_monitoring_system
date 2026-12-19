package com.klinik.model;

import java.math.BigDecimal;

/** Tedavide yapılan işlem (fatura kalemi). */
public record TedaviKalemi(
        Integer islemId,
        String ad,
        Integer adet,
        BigDecimal birimFiyat,
        BigDecimal tutar
) {
}
