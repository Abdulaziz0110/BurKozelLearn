# Burkozel — holat

Paket `uz.burkozel.pro`, minSdk 26, target/compile 35. Modullar:
- `:core:engine` — qoidalar, bot, ehtimollar, savollar (sof Kotlin). `engine/Round.kt` — Burkozel, `games/` — Durak, 108, Pirra, Ishonmayman, To'qqizlik.
- `:core:online` — 2-4 kishilik o'yin: internet va bitta Wi-Fi orqali ulanish, shifrlash, halol tarqatish, botlar, qayta ulanish (sof Kotlin, kutubxonasiz).
- `:app` — ekranlar (Compose), Room, xizmat, yangilovchi.

## O'yinlar (4.0)
- Hamma o'yin bitta interfeysda: `games/Deal.kt` (`moves`, `play`, `look`, `guess`, `quick`, `gain`). Yangi o'yin = bitta fayl + `Kind`, `Rules` va `BoardPlan` da joylashuv.
- `Brain` — hamma o'yin uchun bitta bot va murabbiy: ko'rinmaydigan kartalarni qayta tarqatib, har yurishni oxirigacha o'ynab ko'radi. Yashirin kartaga qaramaydi.
- Burkozel qoidasi (2027-01-02, foydalanuvchi aytgan): ura oladigan odam urishi SHART, berk tashlash faqat ura olmaganda. Istisno (o'zimiz tanladik): 2 ga 2 da sherik yutib tursa, erkin.
- 108, Pirra, Durak, To'qqizlik, Ishonmayman qoidalari xalq orasidagi keng tarqalgan variantlardan olingan; uydagi qoida boshqacha bo'lishi mumkin. Pirra ochkolari: ko'p karta 2, ko'p chillak 1, 2 chillak 1, 10 g'isht 1.
- Darslar `app/src/main/assets/lessons.txt` da: `=== id`, `# sahifa`, `[kartalar]` (P C G H = pika chillak g'isht chervi, `?` = berk, `|` = guruh), `? savol`, `+ to'g'ri`, `- noto'g'ri`, `! izoh`. Testlar tarkibini tekshiradi.

## Internet o'yini qanday ishlaydi
- O'z serverimiz yo'q. Telefonlar bepul ochiq MQTT serverlari orqali gaplashadi: bir vaqtda bir nechtasiga ulanadi, bittasi ishlasa yetadi.
- Shu bilan birga ular bitta Wi-Fi ichida ham bir-birini qidiradi (UDP 47825-47827, keyin TCP): internet bo'lmasa ham, bir telefon tarqatgan Wi-Fi'da ham o'ynaladi.
- Hamma xabar 6 raqamli koddan olingan kalit bilan shifrlanadi (AES-GCM). Server faqat shovqin ko'radi.
- Mezbon bilan har mehmon o'rtasida yana alohida kalit bor (ECDH P-256): kodni bilgan boshqa mehmon birovning kartasini o'qiy olmaydi va uning nomidan gapira olmaydi.
- Kod olgan telefon hakam: qoidani `Deal` tekshiradi. Mehmonga faqat u ko'rishi mumkin bo'lgan narsa boradi.
- Tarqatish halol: mezbon avval o'z sonining muhrini yuboradi, keyin har mehmon o'z sonini qo'shadi, koloda hammasidan chiqadi. Raund oxirida har mehmon telefoni hammasini qayta tekshiradi ("Karta halol tarqatilgan").
- 3-4 kishilik stolda ketgan yoki 40 soniya jim qolgan odam o'rnida bot o'ynaydi, qaytsa joyini oladi; kod bilan yangi odam ham bot o'rniga o'tirishi mumkin.
- Til versiyasi 3: 3.0.x va 2.0.x ilova bilan ulanmaydi, ikkala tomonda "Versiyalar har xil" chiqadi.
- Xabar yo'qolsa qaytariladi, ilova yopilsa o'yin fayldan davom etadi (24 soatgacha).
- Cheklov: koloda mezbon telefonida turadi. Ilova uni ko'rsatmaydi, lekin o'zgartirilgan ilova ko'ra olishi mumkin.
- Ochiq serverlardan EMQX, EMQX-CN va HiveMQ javob berdi (2026-12-25); Eclipse va Mosquitto javob bermadi, zaxira sifatida qoldi.
- Yordam yo'q: maslahat, hisob, ochko, baho, savol onlayn stolda chiqmaydi (test bilan tekshiriladi).

## VERIFIED (avtomatik tekshirilgan)
- Qoidalar: eski 10 ta test va ko'rinish testlari; 3000 raundda 120 ochko saqlanadi; urish majburiyligi.
- Beshta yangi o'yin: 17 xil stolda 150 tadan raund oxirigacha; harakatlar holatga mos; yashirin karta ko'rinmaydi; o'ylaydigan bot tez botdan kuchli.
- Yangi o'yinlar onlayn yadroda: yomon aloqa, qayta ishga tushish, kartalarni tekshirish (9 xil stol).
- Yangi o'yinlar ekranda barmoq bilan oxirigacha (oddiy, kichik, qorong'i ekran), do'st bilan To'qqizlik, hamma darslar tarkibi, mashqlar.
- Onlayn yadro 2, 3, 4 kishi va 2 ga 2 da: xabar yo'qolishi, uzilish, istalgan joyda qayta ishga tushish, botlar, ketish va qaytish, ortiqcha odam, aldamoqchi bo'lgan mezbon va mehmon, buzuq xabarlar, eski versiya.
- Haqiqiy server dasturi (mosquitto) orqali ikki mijoz: TCP va WebSocket. Uchta mijoz serversiz, faqat mahalliy tarmoqda.
- Ochiq serverlar GitHub kompyuteridan (`internet` ishi, har build'da): natija logda "JONLI" qatorlarida.
- Ekranlar (Robolectric, telefonsiz): kod olish, kutish xonasi, sherik tanlash, 2-4 kishilik o'yin, so'z yuborish, uzilish, internetsiz o'yin, raund oxiri, kozelgacha o'yin, chiqish; bot bilan 2, 3, 4 kishi va 2 ga 2; tugamagan o'yinni davom ettirish, xato yurishni qaytarish; hamma mashq turi; sozlamalar.
- Karta harakati: 24 ta to'liq o'yinda harakatdan keyingi stol haqiqiy holatga aynan teng, ko'rinmasligi kerak bo'lgan karta stolda yo'q.
- Do'stga yuborish: kod matnida havola yo'q, "Ilovani yuborish" o'rnatilgan APK'ning aynan o'zini beradi.
- Eski bazadan (1-versiya) yangilanish, zaxira va tiklash, yangilovchi (kichik server bilan), ranglar farqi kamida 4,5:1.
- Emulyator, Android 14 va 9 (`emulator` ishi, har build'da): 3.0.22 ustiga yangilash, bot bilan Burkozel va beshta yangi o'yin, ilova o'ldirilgandan keyin davom etish, haqiqiy internetdagi do'st va bot bilan 3 kishilik o'yin, kod bilan kirish, internetsiz holat.

## IMPLEMENTED-UNVERIFIED (haqiqiy telefonda sinalmagan)
- Ikki va undan ko'p haqiqiy telefon: mobil internet, uy Wi-Fi'si, bir telefon tarqatgan Wi-Fi; ovoz va tebranish; fon xizmati turli telefonlarda.
- So'ramasdan o'rnatiladigan yangilanish.

## NOT-IMPLEMENTED
- Tasodifiy raqib topish, ovozli aloqa.

## Rasmlar va shriftlar
- `tools/art/gen.py` kartalar, echki, ikonkalar (Phosphor, MIT), shriftlar (Commissioner, Caveat — OFL) va ovozlarni yasaydi. Hammasi shu yerda chizilgan yoki ochiq litsenziyali.
