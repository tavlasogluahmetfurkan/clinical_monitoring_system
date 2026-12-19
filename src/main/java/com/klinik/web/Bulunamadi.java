package com.klinik.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class Bulunamadi extends RuntimeException {
    public Bulunamadi() {
        super("Aradığınız kayıt bulunamadı. Silinmiş olabilir.");
    }
}
