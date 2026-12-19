// Silme ve iptal gibi işlemler için onay
document.addEventListener("submit", (e) => {
  const soru = e.target.dataset.onay;
  if (soru && !confirm(soru)) e.preventDefault();
});

// Çizelgede tarih seçilince sayfa hemen açılır
document.querySelectorAll("input[data-otomatik]").forEach((el) =>
  el.addEventListener("change", () => el.value && el.form.submit()));

document.querySelectorAll("[data-yazdir]").forEach((el) => el.addEventListener("click", () => print()));

// Randevu formu: hasta arama ve boş saatler
const form = document.querySelector("#randevu-form");
if (form) {
  const arama = form.querySelector("#hastaMetin");
  const hastaId = form.querySelector("#hastaId");
  const liste = form.querySelector("#hasta-listesi");
  const doktor = form.querySelector("#doktorId");
  const tarih = form.querySelector("#tarih");
  const sure = form.querySelector("#sureDk");
  const saat = form.querySelector("#saat");
  const saatNot = form.querySelector("#saat-not");
  let hastalar = [];
  let zamanlayici;

  const eslestir = () => {
    const h = hastalar.find((x) => x.ad === arama.value);
    hastaId.value = h ? h.id : "";
  };
  arama.addEventListener("input", () => {
    eslestir();
    if (hastaId.value) return;
    clearTimeout(zamanlayici);
    zamanlayici = setTimeout(async () => {
      const yanit = await fetch("/hastalar/ara?q=" + encodeURIComponent(arama.value));
      if (!yanit.ok) return;
      hastalar = await yanit.json();
      liste.replaceChildren(...hastalar.map((h) => new Option(h.ad, h.ad)));
      eslestir();
    }, 200);
  });

  const saatleriGetir = async () => {
    const secili = saat.value || saat.dataset.secili;
    if (!doktor.value || !tarih.value) {
      saat.replaceChildren(new Option("Önce doktor ve tarih seçin", ""));
      return;
    }
    const p = new URLSearchParams({ doktorId: doktor.value, tarih: tarih.value, sure: sure.value });
    if (form.dataset.randevu) p.set("haric", form.dataset.randevu);
    const yanit = await fetch("/randevular/bos-saatler?" + p);
    const saatler = yanit.ok ? await yanit.json() : [];
    saat.replaceChildren(new Option(saatler.length ? "Saat seçin" : "Boş saat yok", ""),
      ...saatler.map((s) => new Option(s, s, false, s === secili)));
    saatNot.textContent = saatler.length ? saatler.length + " uygun başlangıç saati var" : "Başka bir gün veya doktor deneyin";
  };
  [doktor, tarih, sure].forEach((el) => el.addEventListener("change", saatleriGetir));
  saatleriGetir();
}
