package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.config.Oturum;
import com.klinik.depo.*;
import com.klinik.model.*;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Tedavi planları. Planı hekim hazırlar ve kalemlerini yalnızca planın hekimi değiştirir;
 * sekreter ve yönetici onay alır, ödeme alır ve indirim yapar.
 * Adreste "seans" varsa sayfa, hekimin açık seansına dönüş bağlantısı gösterir.
 */
@Controller
@RequestMapping("/planlar")
public class PlanController {
    private final PlanDepo planlar;
    private final HastaDepo hastalar;
    private final IslemDepo islemler;

    public PlanController(PlanDepo planlar, HastaDepo hastalar, IslemDepo islemler) {
        this.planlar = planlar;
        this.hastalar = hastalar;
        this.islemler = islemler;
    }

    @GetMapping
    public String liste(@RequestParam(required = false) String q, @RequestParam(required = false) String durum,
                        @RequestParam(required = false) String odeme, @RequestParam(defaultValue = "0") int sayfa,
                        @AuthenticationPrincipal Oturum oturum, Model m) {
        Integer doktorId = oturum.doktorMu() ? oturum.getDoktorId() : null;
        m.addAttribute("sayfa", planlar.ara(q, durum, oturum.doktorMu() ? null : odeme, doktorId, sayfa));
        m.addAttribute("q", q);
        m.addAttribute("durum", durum);
        m.addAttribute("odeme", odeme);
        return "plan/liste";
    }

    @GetMapping("/yeni")
    public String yeni(@RequestParam int hasta, @RequestParam(required = false) Integer seans, Model m) {
        return yeniForm(hasta, seans, new PlanForm(), m);
    }

    @PostMapping
    public String ekle(@RequestParam int hastaId, @RequestParam(required = false) Integer seans,
                       @Valid @ModelAttribute("form") PlanForm form, BindingResult hatalar,
                       @AuthenticationPrincipal Oturum oturum, Model m, RedirectAttributes r) {
        if (hatalar.hasErrors()) return yeniForm(hastaId, seans, form, m);
        try {
            int id = planlar.ekle(hastaId, oturum.getDoktorId(), form);
            r.addFlashAttribute("mesaj", "Plan açıldı. Şimdi yapılacak tedavileri ekleyin.");
            return "redirect:/planlar/" + id + (seans == null ? "" : "?seans=" + seans);
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return yeniForm(hastaId, seans, form, m);
        }
    }

    private String yeniForm(int hastaId, Integer seans, PlanForm form, Model m) {
        m.addAttribute("h", hastalar.bul(hastaId).orElseThrow(Bulunamadi::new));
        m.addAttribute("alerjiler", hastalar.alerjileri(hastaId));
        m.addAttribute("form", form);
        m.addAttribute("seans", seans);
        return "plan/yeni";
    }

    @GetMapping("/{id}")
    public String ayrinti(@PathVariable int id, @RequestParam(required = false) Integer seans,
                          @AuthenticationPrincipal Oturum oturum, Model m) {
        Plan p = bul(id);
        return ayrinti(p, PlanForm.of(p), seans, oturum, m);
    }

    private String ayrinti(Plan p, PlanForm form, Integer seans, Oturum oturum, Model m) {
        boolean hekimi = p.doktorId().equals(oturum.getDoktorId());
        m.addAttribute("p", p);
        m.addAttribute("form", form);
        m.addAttribute("seans", seans);
        m.addAttribute("hekimi", hekimi);
        m.addAttribute("kalemler", planlar.kalemler(p.planId()));
        m.addAttribute("alerjiler", hastalar.alerjileri(p.hastaId()));
        if (hekimi && p.acik()) m.addAttribute("islemler", islemler.doktorIcin(p.doktorId()));
        if (!oturum.doktorMu()) m.addAttribute("odemeler", planlar.odemeler(p.planId()));
        return "plan/ayrinti";
    }

    @PostMapping("/{id}")
    public String guncelle(@PathVariable int id, @RequestParam(required = false) Integer seans,
                           @Valid @ModelAttribute("form") PlanForm form, BindingResult hatalar,
                           @AuthenticationPrincipal Oturum oturum, Model m, RedirectAttributes r) {
        Plan p = hekimininMi(id, oturum);
        if (hatalar.hasErrors()) return ayrinti(p, form, seans, oturum, m);
        planlar.guncelle(id, form);
        return don(id, seans, "Tanı ve notlar kaydedildi.", r);
    }

    @PostMapping("/{id}/kalemler")
    public String kalemEkle(@PathVariable int id, @RequestParam(required = false) Integer seans,
                            @RequestParam int islemId, @RequestParam(required = false) Integer disNo,
                            @RequestParam(required = false) BigDecimal ucret,
                            @AuthenticationPrincipal Oturum oturum, RedirectAttributes r) {
        hekimininMi(id, oturum);
        if (ucret != null && (ucret.signum() < 0 || ucret.stripTrailingZeros().scale() > 2)) {
            throw new IsKuraliHatasi("Ücreti sıfır veya daha büyük, en fazla iki ondalıklı girin.");
        }
        planlar.kalemEkle(id, islemId, disNo, ucret);
        return don(id, seans, "Tedavi plana eklendi.", r);
    }

    @PostMapping("/{id}/kalemler/{tedaviId}/cikar")
    public String kalemCikar(@PathVariable int id, @PathVariable int tedaviId, @RequestParam(required = false) Integer seans,
                             @AuthenticationPrincipal Oturum oturum, RedirectAttributes r) {
        hekimininMi(id, oturum);
        kalemPlaninMi(id, tedaviId);
        planlar.kalemCikar(tedaviId);
        return don(id, seans, "Tedavi plandan çıkarıldı.", r);
    }

    /** Hasta planı klinikte sözlü olarak kabul etti. */
    @PostMapping("/{id}/onayla")
    public String onayla(@PathVariable int id, @RequestParam(required = false) Integer seans,
                         @AuthenticationPrincipal Oturum oturum, RedirectAttributes r) {
        if (oturum.doktorMu()) hekimininMi(id, oturum);
        planlar.onayla(id);
        return don(id, seans, "Plan onaylandı. Tedaviler seanslarda yapılabilir, ödeme alınabilir.", r);
    }

    @PostMapping("/{id}/kapat")
    public String kapat(@PathVariable int id, @RequestParam(required = false) Integer seans,
                        @AuthenticationPrincipal Oturum oturum, RedirectAttributes r) {
        if (oturum.doktorMu()) hekimininMi(id, oturum);
        String sonuc = planlar.kapat(id);
        return don(id, seans, "IPTAL".equals(sonuc)
                ? "Plan iptal edildi."
                : "Plan kapatıldı. Yapılmamış tedaviler iptal edildi.", r);
    }

    @PostMapping("/{id}/sil")
    public String sil(@PathVariable int id, @AuthenticationPrincipal Oturum oturum, RedirectAttributes r) {
        Plan p = hekimininMi(id, oturum);
        planlar.sil(id);
        r.addFlashAttribute("mesaj", "Plan silindi.");
        return "redirect:/hastalar/" + p.hastaId();
    }

    @PostMapping("/{id}/odemeler")
    public String odemeAl(@PathVariable int id, @RequestParam(required = false) BigDecimal tutar, @RequestParam String yontem,
                          @RequestParam(required = false) String aciklama, RedirectAttributes r) {
        if (tutar == null || tutar.signum() <= 0 || tutar.stripTrailingZeros().scale() > 2) {
            throw new IsKuraliHatasi("Ödeme tutarını sıfırdan büyük ve en fazla iki ondalıklı girin.");
        }
        if (aciklama != null && aciklama.length() > 200) {
            throw new IsKuraliHatasi("Açıklama en fazla 200 karakter olabilir.");
        }
        planlar.odemeAl(id, tutar, yontem, aciklama);
        return don(id, null, "Ödeme alındı.", r);
    }

    @PostMapping("/{id}/odemeler/{odemeId}/iptal")
    public String odemeIptal(@PathVariable int id, @PathVariable int odemeId, RedirectAttributes r) {
        if (planlar.odemeler(id).stream().noneMatch(o -> o.odemeId() == odemeId)) throw new Bulunamadi();
        planlar.odemeIptal(odemeId);
        return don(id, null, "Ödeme iptal edildi.", r);
    }

    @PostMapping("/{id}/indirim")
    public String indirim(@PathVariable int id, @RequestParam(required = false) BigDecimal oran, RedirectAttributes r) {
        planlar.indirim(id, oran);
        return don(id, null, "İndirim uygulandı.", r);
    }

    private Plan bul(int id) {
        return planlar.bul(id).orElseThrow(Bulunamadi::new);
    }

    /** Planı yalnızca hazırlayan hekim değiştirir. */
    private Plan hekimininMi(int id, Oturum oturum) {
        Plan p = bul(id);
        if (!p.doktorId().equals(oturum.getDoktorId())) throw new AccessDeniedException("Başka hekimin planı");
        return p;
    }

    private void kalemPlaninMi(int planId, int tedaviId) {
        if (planlar.kalemler(planId).stream().noneMatch(t -> t.tedaviId() == tedaviId)) throw new Bulunamadi();
    }

    private static String don(int id, Integer seans, String mesaj, RedirectAttributes r) {
        r.addFlashAttribute("mesaj", mesaj);
        return "redirect:/planlar/" + id + (seans == null ? "" : "?seans=" + seans);
    }
}
