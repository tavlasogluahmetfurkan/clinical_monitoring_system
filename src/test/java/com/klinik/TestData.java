package com.klinik;

import com.klinik.model.HastaForm;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.concurrent.ThreadLocalRandom;

/** Testlerin ortak yardımcıları: geçerli T.C. kimlik numarası, uygun gün, deneme hastası. */
public final class TestData {
    private TestData() {
    }

    /** Kontrol basamakları doğru, rastgele bir T.C. kimlik numarası (3 ile başlar, örnek verilerle çakışmaz). */
    public static String gecerliTc() {
        int[] d = new int[11];
        d[0] = 3;
        for (int i = 1; i < 9; i++) d[i] = ThreadLocalRandom.current().nextInt(10);
        int tek = d[0] + d[2] + d[4] + d[6] + d[8], cift = d[1] + d[3] + d[5] + d[7];
        d[9] = ((tek * 7 - cift) % 10 + 10) % 10;
        d[10] = (tek + cift + d[9]) % 10;
        StringBuilder s = new StringBuilder();
        for (int x : d) s.append(x);
        return s.toString();
    }

    /** Bugünden en az {@code gun} gün sonraki ilk pazar olmayan gün. */
    public static LocalDate isGunu(int gun) {
        LocalDate t = LocalDate.now().plusDays(gun);
        return t.getDayOfWeek() == DayOfWeek.SUNDAY ? t.plusDays(1) : t;
    }

    public static LocalDate sonrakiPazar() {
        LocalDate t = LocalDate.now().plusDays(1);
        while (t.getDayOfWeek() != DayOfWeek.SUNDAY) t = t.plusDays(1);
        return t;
    }

    public static HastaForm hasta(String tc) {
        HastaForm f = new HastaForm();
        f.setTcNo(tc);
        f.setAd("Test");
        f.setSoyad("Hastası");
        f.setDogumTarihi(LocalDate.of(1990, 5, 4));
        f.setCinsiyet("K");
        f.setTelefon("05550000000");
        return f;
    }
}
