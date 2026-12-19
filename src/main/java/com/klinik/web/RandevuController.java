package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.config.Oturum;
import com.klinik.depo.*;
import com.klinik.model.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/randevular")
public class RandevuController {
    private final RandevuDepo randevular;
    private final DoktorDepo doktorlar;
    private final HastaDepo hastalar;

    public RandevuController(RandevuDepo randevular, DoktorDepo doktorlar, HastaDepo hastalar) {
        this.randevular = randevular;
        this.doktorlar = doktorlar;
        this.hastalar = hastalar;
    }

    @GetMapping
    public String liste(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bas,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bit,
                        @RequestParam(required = false) Integer doktorId, @RequestParam(required = false) String durum,
                        @RequestParam(defaultValue = "0") int sayfa,
                        @AuthenticationPrincipal Oturum oturum, Model m) {
        if (bas == null) bas = LocalDate.now();
        if (bit == null) bit = bas.plusDays(6);
        if (oturum.doktorMu()) doktorId = oturum.getDoktorId();
        m.addAttribute("sayfa", randevular.ara(bas, bit, doktorId, durum, sayfa));
        m.addAttribute("doktorlar", doktorlar.hepsi());
        m.addAttribute("bas", bas);
        m.addAttribute("bit", bit);
        m.addAttribute("doktorId", doktorId);
        m.addAttribute("durum", durum);
        return "randevu/liste";
    }

    /** Randevu formundaki saat listesi için; fn_bos_saatler fonksiyonunu çağırır. */
    @GetMapping("/bos-saatler")
    @ResponseBody
    public List<String> bosSaatler(@RequestParam int doktorId,
                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tarih,
                                   @RequestParam int sure, @RequestParam(required = false) Integer haric) {
        return randevular.bosSaatler(doktorId, tarih, sure, haric).stream()
                .map(s -> s.toString().substring(0, 5)).toList();
    }

    @GetMapping("/yeni")
    public String yeni(@RequestParam(required = false) Integer hasta, @RequestParam(required = false) Integer doktor,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tarih, Model m) {
        RandevuForm f = new RandevuForm();
        f.setHastaId(hasta);
        f.setDoktorId(doktor);
        f.setTarih(tarih == null ? LocalDate.now() : tarih);
        return form(f, m);
    }

    @GetMapping("/{id}/duzenle")
    public String duzenle(@PathVariable int id, Model m) {
        return form(RandevuForm.of(randevular.bul(id).orElseThrow(Bulunamadi::new)), m);
    }

    @PostMapping
    public String ekle(@Valid @ModelAttribute("form") RandevuForm form, BindingResult hatalar, Model m, RedirectAttributes r) {
        return kaydet(null, form, hatalar, m, r);
    }

    @PostMapping("/{id}")
    public String guncelle(@PathVariable int id, @Valid @ModelAttribute("form") RandevuForm form, BindingResult hatalar,
                           Model m, RedirectAttributes r) {
        return kaydet(id, form, hatalar, m, r);
    }

    private String kaydet(Integer id, RandevuForm form, BindingResult hatalar, Model m, RedirectAttributes r) {
        form.setRandevuId(id);
        if (hatalar.hasErrors()) return form(form, m);
        try {
            if (id == null) randevular.ekle(form);
            else randevular.guncelle(id, form);
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return form(form, m);
        }
        r.addFlashAttribute("mesaj", id == null ? "Randevu verildi." : "Randevu güncellendi.");
        return "redirect:/?tarih=" + form.getTarih();
    }

    @PostMapping("/{id}/durum")
    public String durum(@PathVariable int id, @RequestParam String durum, @AuthenticationPrincipal Oturum oturum,
                        RedirectAttributes r) {
        Randevu randevu = randevular.bul(id).orElseThrow(Bulunamadi::new);
        if (oturum.doktorMu() && !randevu.doktorId().equals(oturum.getDoktorId())) {
            throw new AccessDeniedException("Başka doktorun randevusu");
        }
        randevular.durumDegistir(id, durum);
        r.addFlashAttribute("mesaj", switch (durum) {
            case "IPTAL" -> "Randevu iptal edildi.";
            case "GELMEDI" -> "Hasta gelmedi olarak işaretlendi.";
            default -> "Randevu yeniden planlandı.";
        });
        return "redirect:/?tarih=" + randevu.baslangic().toLocalDate();
    }

    @PostMapping("/{id}/sil")
    public String sil(@PathVariable int id, RedirectAttributes r) {
        randevular.sil(id);
        r.addFlashAttribute("mesaj", "Randevu silindi.");
        return "redirect:/randevular";
    }

    private String form(RandevuForm form, Model m) {
        m.addAttribute("form", form);
        m.addAttribute("doktorlar", doktorlar.aktifler());
        m.addAttribute("seciliHasta", form.getHastaId() == null ? null
                : hastalar.bul(form.getHastaId()).map(h -> HastaController.etiketli(h).ad()).orElse(null));
        return "randevu/form";
    }
}
