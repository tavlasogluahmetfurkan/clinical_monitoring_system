package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.depo.*;
import com.klinik.model.Fatura;
import java.math.BigDecimal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/faturalar")
public class FaturaController {
    private final FaturaDepo faturalar;
    private final TedaviDepo tedaviler;

    public FaturaController(FaturaDepo faturalar, TedaviDepo tedaviler) {
        this.faturalar = faturalar;
        this.tedaviler = tedaviler;
    }

    @GetMapping
    public String liste(@RequestParam(required = false) String q, @RequestParam(required = false) String durum,
                        @RequestParam(defaultValue = "0") int sayfa, Model m) {
        m.addAttribute("sayfa", faturalar.ara(q, durum, sayfa));
        m.addAttribute("q", q);
        m.addAttribute("durum", durum);
        return "fatura/liste";
    }

    @GetMapping("/{id}")
    public String ayrinti(@PathVariable int id, Model m) {
        Fatura f = faturalar.bul(id).orElseThrow(Bulunamadi::new);
        m.addAttribute("f", f);
        m.addAttribute("kalemler", tedaviler.kalemler(f.tedaviId()));
        m.addAttribute("odemeler", faturalar.odemeler(id));
        return "fatura/ayrinti";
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
        faturalar.odemeAl(id, tutar, yontem, aciklama);
        return don(id, "Ödeme alındı.", r);
    }

    @PostMapping("/{id}/odemeler/{odemeId}/iptal")
    public String odemeIptal(@PathVariable int id, @PathVariable int odemeId, RedirectAttributes r) {
        faturalar.odemeIptal(odemeId);
        return don(id, "Ödeme iptal edildi.", r);
    }

    @PostMapping("/{id}/indirim")
    public String indirim(@PathVariable int id, @RequestParam(required = false) BigDecimal oran, RedirectAttributes r) {
        faturalar.indirim(id, oran);
        return don(id, "İndirim uygulandı.", r);
    }

    private static String don(int id, String mesaj, RedirectAttributes r) {
        r.addFlashAttribute("mesaj", mesaj);
        return "redirect:/faturalar/" + id;
    }
}
