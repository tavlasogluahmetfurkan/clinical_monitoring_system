package com.klinik.config;

/** Veritabanının reddettiği işlem. Mesajı doğrudan kullanıcıya gösterilir. */
public class IsKuraliHatasi extends RuntimeException {
    public IsKuraliHatasi(String mesaj) {
        super(mesaj);
    }
}
