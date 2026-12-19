package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.config.Oturum;
import com.klinik.depo.*;
import com.klinik.model.*;
import jakarta.validation.Valid;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tedavi kaydını yalnızca randevunun doktoru oluşturur ve değiştirir. */
@Controller
@RequestMapping("/tedaviler")
public class TedaviController {
    private final TedaviDepo tedaviler;
    private final RandevuDepo randevular;
    private final HastaDepo hastalar;
    private final IslemDepo islemler;
    private final TanimDepo tanimlar;

    public TedaviController(TedaviDepo tedaviler, RandevuDepo randevular, HastaDepo hastalar,
                            IslemDepo islemler, TanimDepo tanimlar) {
        this.tedaviler = tedaviler;
        this.randevular = randevular;
        this.hastalar = hastalar;
        this.islemler = islemler;
        this.tanimlar = tanimlar;
    }

    @GetMapping("/yeni")
    public String yeni(@RequestParam int randevu, @AuthenticationPrincipal Oturum o, Model m) {
        Randevu r = randevular.bul(randevu).orElseThrow(Bulunamadi::new);
        if (r.tedaviId() != null) return "redirect:/tedaviler/" + r.tedaviId();
        return yeniForm(r, new TedaviForm(), o, m);
    }

    @PostMapping
    public String kaydet(@RequestParam int randevuId, @Valid @ModelAttribute("form") TedaviForm form, BindingResult hatalar,
                         @AuthenticationPrincipal Oturum o, Model m, RedirectAttributes ra) {
        Randevu r = randevular.bul(randevuId).orElseThrow(Bulunamadi::new);
        kendisininMi(o, r.doktorId());
        if (hatalar.hasErrors()) return yeniForm(r, form, o, m);
        try {
            int id = tedaviler.kaydet(randevuId, form);
            ra.addFlashAttribute("mesaj", "Tedavi kaydedildi ve faturası açıldı. Şimdi yapılan işlemleri ekleyin.");
            return "redirect:/tedaviler/" + id;
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return yeniForm(r, form, o, m);
        }
    }

    private String yeniForm(Randevu r, TedaviForm form, Oturum o, Model m) {
        kendisininMi(o, r.doktorId());
        m.addAttribute("form", form);
        m.addAttribute("r", r);
        m.addAttribute("h", hastalar.bul(r.hastaId()).orElseThrow(Bulunamadi::new));
        m.addAttribute("alerjiler", hastalar.alerjileri(r.hastaId()));
        m.addAttribute("gecmis", tedaviler.hastanin(r.hastaId()));
        return "tedavi/yeni";
    }

    @GetMapping("/{id}")
    public String ayrinti(@PathVariable int id, @AuthenticationPrincipal Oturum o, Model m) {
        Tedavi t = bul(id);
        TedaviForm f = new TedaviForm();
        f.setTani(t.tani());
        f.setNotlar(t.notlar());
        return ayrinti(t, f, o, m);
    }

    private String ayrinti(Tedavi t, TedaviForm f, Oturum o, Model m) {
        m.addAttribute("t", t);
        m.addAttribute("form", f);
        m.addAttribute("duzenlenebilir", t.doktorId().equals(o.getDoktorId()));
        m.addAttribute("alerjiler", hastalar.alerjileri(t.hastaId()));
        m.addAttribute("kalemler", tedaviler.kalemler(t.tedaviId()));
        m.addAttribute("recete", tedaviler.recete(t.tedaviId()));
        m.addAttribute("islemler", islemler.doktorIcin(t.doktorId()));
        m.addAttribute("ilaclar", tanimlar.hepsi(TanimDepo.Tur.ILAC));
        return "tedavi/ayrinti";
    }

    @GetMapping("/{id}/recete")
    public String recete(@PathVariable int id, Model m) {
        Tedavi t = bul(id);
        m.addAttribute("t", t);
        m.addAttribute("h", hastalar.bul(t.hastaId()).orElseThrow(Bulunamadi::new));
        m.addAttribute("recete", tedaviler.recete(id));
        return "tedavi/recete";
    }

    @PostMapping("/{id}")
    public String guncelle(@PathVariable int id, @Valid @ModelAttribute("form") TedaviForm form, BindingResult hatalar,
                           @AuthenticationPrincipal Oturum o, Model m, RedirectAttributes ra) {
        Tedavi t = bul(id);
        kendisininMi(o, t.doktorId());
        if (hatalar.hasErrors()) return ayrinti(t, form, o, m);
        tedaviler.guncelle(id, form);
        return don(id, "Tanı ve notlar kaydedildi.", ra);
    }

    @PostMapping("/{id}/islemler")
    public String islemEkle(@PathVariable int id, @RequestParam int islemId, @RequestParam(defaultValue = "1") int adet,
                            @AuthenticationPrincipal Oturum o, RedirectAttributes ra) {
        kendisininMi(o, bul(id).doktorId());
        tedaviler.islemEkle(id, islemId, adet);
        return don(id, "İşlem eklendi.", ra);
    }

    @PostMapping("/{id}/islemler/{islemId}/sil")
    public String islemSil(@PathVariable int id, @PathVariable int islemId, @AuthenticationPrincipal Oturum o,
                           RedirectAttributes ra) {
        kendisininMi(o, bul(id).doktorId());
        tedaviler.islemSil(id, islemId);
        return don(id, "İşlem çıkarıldı.", ra);
    }

    @PostMapping("/{id}/recete")
    public String ilacEkle(@PathVariable int id, @RequestParam int ilacId, @RequestParam(required = false) String doz,
                           @RequestParam(required = false) String kullanim, @RequestParam int gun,
                           @AuthenticationPrincipal Oturum o, RedirectAttributes ra) {
        kendisininMi(o, bul(id).doktorId());
        if (doz == null || kullanim == null || doz.length() > 60 || kullanim.length() > 160) {
            throw new IsKuraliHatasi("Doz (en fazla 60 karakter) ve kullanım şeklini (en fazla 160 karakter) girin.");
        }
        tedaviler.ilacEkle(id, ilacId, doz, kullanim, gun);
        return don(id, "İlaç reçeteye yazıldı.", ra);
    }

    @PostMapping("/{id}/recete/{ilacId}/sil")
    public String ilacSil(@PathVariable int id, @PathVariable int ilacId, @AuthenticationPrincipal Oturum o,
                          RedirectAttributes ra) {
        kendisininMi(o, bul(id).doktorId());
        tedaviler.ilacSil(id, ilacId);
        return don(id, "İlaç reçeteden çıkarıldı.", ra);
    }

    private Tedavi bul(int id) {
        return tedaviler.bul(id).orElseThrow(Bulunamadi::new);
    }

    private static String don(int id, String mesaj, RedirectAttributes ra) {
        ra.addFlashAttribute("mesaj", mesaj);
        return "redirect:/tedaviler/" + id;
    }

    private static void kendisininMi(Oturum o, Integer doktorId) {
        if (!doktorId.equals(o.getDoktorId())) throw new AccessDeniedException("Başka doktorun hastası");
    }
}
