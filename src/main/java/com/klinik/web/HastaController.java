package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.config.Oturum;
import com.klinik.depo.*;
import com.klinik.model.*;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/hastalar")
public class HastaController {
    private final HastaDepo hastalar;
    private final RandevuDepo randevular;
    private final PlanDepo planlar;
    private final SeansDepo seanslar;
    private final TanimDepo tanimlar;
    private final PasswordEncoder sifreleyici;

    public HastaController(HastaDepo hastalar, RandevuDepo randevular, PlanDepo planlar,
                           SeansDepo seanslar, TanimDepo tanimlar, PasswordEncoder sifreleyici) {
        this.hastalar = hastalar;
        this.randevular = randevular;
        this.planlar = planlar;
        this.seanslar = seanslar;
        this.tanimlar = tanimlar;
        this.sifreleyici = sifreleyici;
    }

    @GetMapping
    public String liste(@RequestParam(required = false) String q, @RequestParam(defaultValue = "false") boolean arsiv,
                        @RequestParam(defaultValue = "0") int sayfa, Model m) {
        m.addAttribute("sayfa", hastalar.ara(q, arsiv, sayfa));
        m.addAttribute("q", q);
        m.addAttribute("arsiv", arsiv);
        return "hasta/liste";
    }

    /** Açılır listelerde hastayı ayırt etmek için ad ve telefon birlikte gösterilir. */
    static Secenek etiketli(Hasta h) {
        return new Secenek(h.hastaId(), h.tamAd() + ", " + h.telefon());
    }

    @GetMapping("/{id}")
    public String ayrinti(@PathVariable int id, @AuthenticationPrincipal Oturum oturum, Model m) {
        m.addAttribute("h", hastalar.bul(id).orElseThrow(Bulunamadi::new));
        m.addAttribute("alerjiler", hastalar.alerjileri(id));
        m.addAttribute("randevular", randevular.hastanin(id));
        m.addAttribute("planlar", planlar.hastanin(id));
        // Diş şeması ve tedavi geçmişini sekreter, ödeme ayrıntısını hekim görmez.
        if (!"SEKRETER".equals(oturum.getRol())) {
            m.addAttribute("sema", seanslar.disSemasi(id));
            m.addAttribute("yapilanlar", seanslar.yapilanlar(id));
        }
        if (!oturum.doktorMu()) m.addAttribute("hesap", hastalar.hesabi(id).orElse(null));
        return "hasta/ayrinti";
    }

    @GetMapping("/yeni")
    public String yeni(Model m) {
        return form(new HastaForm(), m);
    }

    @GetMapping("/{id}/duzenle")
    public String duzenle(@PathVariable int id, Model m) {
        Hasta h = hastalar.bul(id).orElseThrow(Bulunamadi::new);
        return form(HastaForm.of(h, hastalar.alerjileri(id).stream().map(Secenek::id).toList()), m);
    }

    @PostMapping
    public String ekle(@Valid @ModelAttribute("form") HastaForm form, BindingResult hatalar, Model m, RedirectAttributes r) {
        if (hatalar.hasErrors()) return form(form, m);
        try {
            int id = hastalar.ekle(form);
            r.addFlashAttribute("mesaj", "Hasta kaydedildi.");
            return "redirect:/hastalar/" + id;
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return form(form, m);
        }
    }

    @PostMapping("/{id}")
    public String guncelle(@PathVariable int id, @Valid @ModelAttribute("form") HastaForm form, BindingResult hatalar,
                           Model m, RedirectAttributes r) {
        form.setHastaId(id);
        if (hatalar.hasErrors()) return form(form, m);
        try {
            hastalar.guncelle(id, form);
            r.addFlashAttribute("mesaj", "Hasta bilgileri güncellendi.");
            return "redirect:/hastalar/" + id;
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return form(form, m);
        }
    }

    @PostMapping("/{id}/sil")
    public String sil(@PathVariable int id, RedirectAttributes r) {
        r.addFlashAttribute("mesaj", "SILINDI".equals(hastalar.sil(id))
                ? "Hasta silindi."
                : "Hastanın geçmiş kayıtları olduğu için silinmedi, arşive taşındı.");
        return "redirect:/hastalar";
    }

    /** Hastaya giriş hesabı açar; hasta kendi randevu, tedavi planı ve ödemelerini görebilir. */
    @PostMapping("/{id}/hesap")
    public String hesapAc(@PathVariable int id, @RequestParam(required = false) String kullaniciAdi,
                          @RequestParam(required = false) String sifre, RedirectAttributes r) {
        String ad = kullaniciAdi == null ? "" : kullaniciAdi.replace('İ', 'i').replace('ı', 'i').toLowerCase(java.util.Locale.ROOT);
        if (!ad.matches("[a-z0-9._-]{3,50}")) {
            throw new IsKuraliHatasi("Kullanıcı adı 3-50 karakter olmalı; küçük harf (a-z), rakam, nokta, tire kullanın.");
        }
        if (sifre == null || sifre.length() < 8 || sifre.length() > 72) {
            throw new IsKuraliHatasi("İlk şifre en az 8 karakter olmalı.");
        }
        hastalar.hesapAc(id, ad, sifreleyici.encode(sifre));
        r.addFlashAttribute("mesaj", "Hasta hesabı açıldı. Kullanıcı adını ve şifreyi hastaya iletin.");
        return "redirect:/hastalar/" + id;
    }

    @PostMapping("/{id}/hesap/kapat")
    public String hesapKapat(@PathVariable int id, RedirectAttributes r) {
        hastalar.hesapKapat(id);
        r.addFlashAttribute("mesaj", "Hasta hesabı kapatıldı. Kayıtları silinmedi.");
        return "redirect:/hastalar/" + id;
    }

    private String form(HastaForm form, Model m) {
        m.addAttribute("form", form);
        m.addAttribute("iller", tanimlar.iller());
        m.addAttribute("alerjiler", tanimlar.hepsi(TanimDepo.Tur.ALERJI));
        m.addAttribute("kanGruplari", List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "0+", "0-"));
        return "hasta/form";
    }
}
