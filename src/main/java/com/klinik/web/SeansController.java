package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.config.Oturum;
import com.klinik.depo.*;
import com.klinik.model.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Seans: hekimin randevu sırasında çalıştığı ekran. Planlardaki bekleyen işleri yapıldı
 * işaretler, not ve reçete yazar, sonunda seansı kapatır. Yalnızca randevunun hekimi
 * değiştirir; yönetici yalnızca görür.
 */
@Controller
@RequestMapping("/seanslar/{id}")
public class SeansController {
    private final SeansDepo seanslar;
    private final RandevuDepo randevular;
    private final HastaDepo hastalar;
    private final PlanDepo planlar;
    private final IslemDepo islemler;
    private final TanimDepo tanimlar;

    public SeansController(SeansDepo seanslar, RandevuDepo randevular, HastaDepo hastalar, PlanDepo planlar,
                           IslemDepo islemler, TanimDepo tanimlar) {
        this.seanslar = seanslar;
        this.randevular = randevular;
        this.hastalar = hastalar;
        this.planlar = planlar;
        this.islemler = islemler;
        this.tanimlar = tanimlar;
    }

    @GetMapping
    public String ekran(@PathVariable int id, @AuthenticationPrincipal Oturum o, Model m) {
        Randevu r = bul(id);
        if (!r.seansVar()) return "redirect:/hastalar/" + r.hastaId();
        boolean hekimi = r.doktorId().equals(o.getDoktorId());
        m.addAttribute("r", r);
        m.addAttribute("hekimi", hekimi);
        m.addAttribute("acik", hekimi && r.planlandi());
        m.addAttribute("h", hastalar.bul(r.hastaId()).orElseThrow(Bulunamadi::new));
        m.addAttribute("alerjiler", hastalar.alerjileri(r.hastaId()));
        m.addAttribute("sema", seanslar.disSemasi(r.hastaId()));
        m.addAttribute("yapilanlar", seanslar.seanstaYapilanlar(id));
        m.addAttribute("recete", seanslar.recete(id));
        m.addAttribute("planlar", planlar.hastanin(r.hastaId()));
        if (hekimi) m.addAttribute("ilaclar", tanimlar.hepsi(TanimDepo.Tur.ILAC));
        if (hekimi && r.planlandi()) {
            m.addAttribute("bekleyenler", seanslar.bekleyenler(r.hastaId()));
            m.addAttribute("onayliPlanlar", planlar.onayliPlanlari(r.hastaId()));
            m.addAttribute("islemler", islemler.doktorIcin(r.doktorId()));
        }
        return "seans/ekran";
    }

    @PostMapping("/not")
    public String not(@PathVariable int id, @RequestParam(required = false) String notlar,
                      @AuthenticationPrincipal Oturum o, RedirectAttributes ra) {
        hekimininMi(id, o);
        notUzunlugu(notlar);
        seanslar.notKaydet(id, notlar);
        return don(id, "Seans notu kaydedildi.", ra);
    }

    @PostMapping("/kapat")
    public String kapat(@PathVariable int id, @RequestParam(required = false) String notlar,
                        @AuthenticationPrincipal Oturum o, RedirectAttributes ra) {
        Randevu r = hekimininMi(id, o);
        notUzunlugu(notlar);
        seanslar.kapat(id, notlar);
        ra.addFlashAttribute("mesaj", "Seans kapatıldı. " + r.hasta() + " için randevu tamamlandı.");
        return "redirect:/?tarih=" + r.baslangic().toLocalDate();
    }

    @PostMapping("/yap")
    public String yap(@PathVariable int id, @RequestParam int tedaviId, @AuthenticationPrincipal Oturum o,
                      RedirectAttributes ra) {
        hekimininMi(id, o);
        seanslar.yap(tedaviId, id);
        return don(id, "Tedavi bu seansta yapıldı olarak işaretlendi.", ra);
    }

    @PostMapping("/geri-al")
    public String geriAl(@PathVariable int id, @RequestParam int tedaviId, @AuthenticationPrincipal Oturum o,
                         RedirectAttributes ra) {
        hekimininMi(id, o);
        if (seanslar.seanstaYapilanlar(id).stream().noneMatch(t -> t.tedaviId() == tedaviId)) throw new Bulunamadi();
        seanslar.geriAl(tedaviId);
        return don(id, "İşaret geri alındı; tedavi yeniden bekleyen işler arasında.", ra);
    }

    /** Planda olmayan bir iş seansta yapıldıysa: plana eklenir ve yapıldı işaretlenir. */
    @PostMapping("/islem")
    public String islem(@PathVariable int id, @RequestParam int planId, @RequestParam int islemId,
                        @RequestParam(required = false) Integer disNo, @AuthenticationPrincipal Oturum o,
                        RedirectAttributes ra) {
        Randevu r = hekimininMi(id, o);
        if (planlar.onayliPlanlari(r.hastaId()).stream().noneMatch(p -> p.planId() == planId)) {
            throw new IsKuraliHatasi("Bu iş yalnızca hastanın onaylanmış bir planına eklenebilir.");
        }
        seanslar.ekleVeYap(id, planId, islemId, disNo);
        return don(id, "Tedavi plana eklendi ve bu seansta yapıldı olarak işaretlendi.", ra);
    }

    @PostMapping("/recete")
    public String ilacEkle(@PathVariable int id, @RequestParam int ilacId, @RequestParam(required = false) String doz,
                           @RequestParam(required = false) String kullanim, @RequestParam int gun,
                           @AuthenticationPrincipal Oturum o, RedirectAttributes ra) {
        hekimininMi(id, o);
        if (doz == null || kullanim == null || doz.length() > 60 || kullanim.length() > 160) {
            throw new IsKuraliHatasi("Doz (en fazla 60 karakter) ve kullanım şeklini (en fazla 160 karakter) girin.");
        }
        seanslar.ilacEkle(id, ilacId, doz, kullanim, gun);
        return don(id, "İlaç reçeteye yazıldı.", ra);
    }

    @PostMapping("/recete/{ilacId}/sil")
    public String ilacSil(@PathVariable int id, @PathVariable int ilacId, @AuthenticationPrincipal Oturum o,
                          RedirectAttributes ra) {
        hekimininMi(id, o);
        seanslar.ilacSil(id, ilacId);
        return don(id, "İlaç reçeteden çıkarıldı.", ra);
    }

    @GetMapping("/recete")
    public String receteYazdir(@PathVariable int id, Model m) {
        Randevu r = bul(id);
        m.addAttribute("r", r);
        m.addAttribute("h", hastalar.bul(r.hastaId()).orElseThrow(Bulunamadi::new));
        m.addAttribute("recete", seanslar.recete(id));
        return "seans/recete";
    }

    private Randevu bul(int id) {
        return randevular.bul(id).orElseThrow(Bulunamadi::new);
    }

    private Randevu hekimininMi(int id, Oturum o) {
        Randevu r = bul(id);
        if (!r.doktorId().equals(o.getDoktorId())) throw new AccessDeniedException("Başka hekimin randevusu");
        return r;
    }

    private static void notUzunlugu(String notlar) {
        if (notlar != null && notlar.length() > 5000) throw new IsKuraliHatasi("Seans notu en fazla 5000 karakter olabilir.");
    }

    private static String don(int id, String mesaj, RedirectAttributes ra) {
        ra.addFlashAttribute("mesaj", mesaj);
        return "redirect:/seanslar/" + id;
    }
}
