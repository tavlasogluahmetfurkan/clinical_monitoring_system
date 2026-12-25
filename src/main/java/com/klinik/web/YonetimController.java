package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.depo.*;
import com.klinik.model.AylikGelir;
import com.klinik.model.Secenek;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Raporlar, hazır sorgular, tanımlar ve denetim günlüğü */
@Controller
public class YonetimController {
    private final RaporDepo raporlar;
    private final TanimDepo tanimlar;

    public YonetimController(RaporDepo raporlar, TanimDepo tanimlar) {
        this.raporlar = raporlar;
        this.tanimlar = tanimlar;
    }

    @GetMapping("/raporlar")
    public String raporlar(@RequestParam(required = false) Integer yil,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bas,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bit,
                           Model m) {
        LocalDate bugun = LocalDate.now();
        int y = yil == null || yil < 2000 || yil > 2100 ? bugun.getYear() : yil;
        if (bas == null) bas = bugun.minusDays(29);
        if (bit == null) bit = bugun;
        List<AylikGelir> aylik = raporlar.aylikGelir(y);
        m.addAttribute("yil", y);
        m.addAttribute("bas", bas);
        m.addAttribute("bit", bit);
        m.addAttribute("aylik", aylik);
        m.addAttribute("tavan", eksenTavani(aylik));
        m.addAttribute("doktorlar", raporlar.doktorPerformansi(bas, bit));
        return "yonetim/raporlar";
    }

    /** Grafiğin üst sınırı: en büyük değerden küçük olmayan, dörde bölünebilen yuvarlak sayı. */
    private static long eksenTavani(List<AylikGelir> aylik) {
        double enBuyuk = aylik.stream().mapToDouble(a -> a.yapilan().max(a.tahsilat()).doubleValue()).max().orElse(0);
        long adim = 1000;
        while (true) {
            for (int kat : new int[]{1, 2, 4, 6, 8}) {
                if (adim * kat >= enBuyuk) return adim * kat;
            }
            adim *= 10;
        }
    }

    @GetMapping("/sorgular")
    public String sorgular(@RequestParam(required = false) HazirSorgu sec,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bas,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bit,
                           @RequestParam(required = false) String metin, Model m) {
        if (bas == null) bas = LocalDate.now().minusMonths(3);
        if (bit == null) bit = LocalDate.now();
        m.addAttribute("sorgular", HazirSorgu.values());
        m.addAttribute("sec", sec);
        m.addAttribute("bas", bas);
        m.addAttribute("bit", bit);
        m.addAttribute("metin", metin);
        if (sec != null) {
            Map<String, Object> p = new HashMap<>();
            p.put("bas", bas);
            p.put("bit", bit);
            p.put("metin", metin == null ? "" : metin);
            m.addAttribute("satirlar", raporlar.calistir(sec, p));
        }
        return "yonetim/sorgular";
    }

    @GetMapping("/tanimlar")
    public String tanimlar(Model m) {
        Map<TanimDepo.Tur, List<Secenek>> hepsi = new EnumMap<>(TanimDepo.Tur.class);
        for (TanimDepo.Tur t : TanimDepo.Tur.values()) hepsi.put(t, tanimlar.hepsi(t));
        m.addAttribute("tanimlar", hepsi);
        return "yonetim/tanimlar";
    }

    @PostMapping("/tanimlar/{tur}")
    public String tanimEkle(@PathVariable TanimDepo.Tur tur, @RequestParam(required = false) String ad, RedirectAttributes r) {
        if (ad == null || ad.length() > 80) throw new IsKuraliHatasi("1-80 karakter arasında bir ad girin.");
        tanimlar.ekle(tur, ad);
        r.addFlashAttribute("mesaj", "“" + ad + "” eklendi.");
        return "redirect:/tanimlar";
    }

    @PostMapping("/tanimlar/{tur}/{id}/sil")
    public String tanimSil(@PathVariable TanimDepo.Tur tur, @PathVariable int id, RedirectAttributes r) {
        tanimlar.sil(tur, id);
        r.addFlashAttribute("mesaj", "Kayıt silindi.");
        return "redirect:/tanimlar";
    }

    @GetMapping("/gunluk")
    public String gunluk(@RequestParam(required = false) String tablo, @RequestParam(defaultValue = "0") int sayfa, Model m) {
        m.addAttribute("sayfa", raporlar.gunluk(tablo, sayfa));
        m.addAttribute("tablo", tablo);
        m.addAttribute("tablolar", List.of("hasta", "randevu", "tedavi_plani", "tedavi", "odeme", "islem", "doktor", "kullanici"));
        return "yonetim/gunluk";
    }
}
