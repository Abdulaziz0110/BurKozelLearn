# Burkozel Pro — STATUS

Paket: `uz.burkozel.pro`, minSdk 26, target/compile 35. Modullar: `:app` (Compose UI, Room), `:core:engine` (sof Kotlin mantiq + testlar).

## VERIFIED (shu yerda haqiqatda tekshirildi)
- Engine Kotlin kompilyatori bilan `-Werror` rejimida kompilyatsiya qilindi, 10 ta test o'tdi:
  karta qiymatlari va bosish qoidalari, jarima chegaralari, 3000 tasodifiy raundda kartalar saqlanishi va 120 ochko,
  ko'zir almashishi, 2 kishida yashirin kartani yutqazgan olishi, yashirin karta oluvchini oldindan aytish (500+ holat),
  T ni 6 ga almashtirish, Bura, determinizatsiya izchilligi, gipergeometrik formula (brute force bilan),
  barcha savol turlari o'z kaliti bilan to'g'ri baholanishi, baholash/yulduzlar,
  Monte-Karlo bot oddiy botdan kuchli (o'rtacha jarima 0.83 vs 1.92).
- Ilovaning butun Kotlin kodi Compose/Room/Navigation/Lifecycle API imzolariga qarshi tip-tekshiruvdan xatosiz o'tdi.
- `CurriculumTest` (4 test) o'tdi: qadamlar izchil, ochilish ketma-ket, har bir mashq turi qurila oladi, sozlamalar chegaralanadi.
- ViewModel'lar JVM'da haqiqiy korutinlar bilan ishga tushirildi: o'quv yo'lidagi barcha 13 mashq, Kunlik mashq,
  barcha 9 o'yin qadami va erkin o'yin (kozelgacha) oxirigacha o'ynaldi; natija, yulduz va saqlash ishladi.
- `tools/verify.py`: barcha R.string/R.array kalitlari mavjud, format argumentlari soni va turi mos,
  ichki importlar, opt-in'lar, `!!`/runBlocking/reversed/removeFirst yo'q, BOM va ko'rinmas belgi yo'q,
  handler va LazyListScope ichida composable chaqiruv yo'q, mutableStateOf faqat remember ichida — 0 xato.
- `tools/gen_strings.py`: apostroflar avtomatik ekranlanadi, argumentsiz matnda % yo'q.
- Workflow fayli faqat ASCII, YAML sintaksisi to'g'ri.

## IMPLEMENTED-UNVERIFIED (kod yozilgan, lekin bu yerda tekshirib bo'lmadi)
- Gradle/AGP/KSP build (bu muhitda Maven repozitoriyalari yopiq) — GitHub Actions'da birinchi marta tekshiriladi.
- Telefondagi ko'rinish: kartalar o'lchami, panellar, aylantirish; Room bazasi qurilmada.
- Telefonda Monte-Karlo tezligi (maslahat ~1.3 s, kuchli bot ~1.1 s deb mo'ljallangan).

## NOT-IMPLEMENTED
- O'yin o'rtasida chiqib ketilsa, joriy raund saqlanmaydi (o'quv progressi va statistika saqlanadi).
- Odamlar bilan onlayn/Bluetooth o'yin, landshaft rejim, ovoz.

## Qoida bo'yicha taxminlar
- Bura e'lon qilinsa raund tugaydi, qolgan barcha kartalar Bura egasiga o'tadi.
- Yopiq tashlangan kartalarni hech kim ko'rmaydi (Erkin o'yinda "yutgan ko'radi" sozlamasi bor).
- Bura'dan boshqa maxsus kombinatsiya yo'q.
