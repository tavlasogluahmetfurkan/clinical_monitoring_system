package com.klinik.config;

import java.util.List;
import lombok.Getter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;

/** Giriş yapmış kullanıcı. */
@Getter
public class Oturum extends User {
    private final Integer kullaniciId;
    private final String adSoyad;
    private final String rol;
    private final String rolAdi;
    /** Yalnızca doktorlarda dolu. */
    private final Integer doktorId;

    public Oturum(Integer kullaniciId, String kullaniciAdi, String sifreHash, boolean aktif,
                  String adSoyad, String rol, String rolAdi, Integer doktorId) {
        super(kullaniciAdi, sifreHash, aktif, true, true, true, List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
        this.kullaniciId = kullaniciId;
        this.adSoyad = adSoyad;
        this.rol = rol;
        this.rolAdi = rolAdi;
        this.doktorId = doktorId;
    }

    public boolean doktorMu() {
        return "DOKTOR".equals(rol);
    }

    public static Integer aktifKullaniciId() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.getPrincipal() instanceof Oturum o ? o.getKullaniciId() : null;
    }
}
