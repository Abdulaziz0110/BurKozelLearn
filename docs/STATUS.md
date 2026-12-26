# Burkozel — holat

Paket `uz.burkozel.pro`, minSdk 26, target/compile 35. Modullar:
- `:core:engine` — qoidalar, bot, ehtimollar, savollar (sof Kotlin). `Round.kt` 1-versiyadan beri o'zgarmagan.
- `:core:online` — ikki kishilik o'yin: ulanish, shifrlash, halol tarqatish, qayta ulanish (sof Kotlin, kutubxonasiz).
- `:app` — ekranlar (Compose), Room, xizmat, yangilovchi.

## Internet o'yini qanday ishlaydi
- O'z serverimiz yo'q. Ikki telefon bepul ochiq MQTT serverlari orqali gaplashadi: bir vaqtda bir nechtasiga ulanadi, bittasi ishlasa yetadi.
- Hamma xabar 6 raqamli koddan olingan kalit bilan shifrlanadi (AES-GCM). Server faqat shovqin ko'radi.
- Kod olgan telefon hakam: qoidani `Round` tekshiradi. Mehmonga faqat u ko'rishi mumkin bo'lgan narsa boradi.
- Tarqatish halol: mezbon avval o'z sonining muhrini yuboradi, keyin mehmon o'z sonini qo'shadi, koloda ikkalasidan chiqadi. Raund oxirida mehmon telefoni hammasini qayta tekshiradi ("Karta halol tarqatilgan").
- Xabar yo'qolsa qaytariladi, ilova yopilsa o'yin fayldan davom etadi (24 soatgacha).
- Cheklov: koloda mezbon telefonida turadi. Ilova uni ko'rsatmaydi, lekin o'zgartirilgan ilova ko'ra olishi mumkin.
- Ochiq serverlardan EMQX, EMQX-CN va HiveMQ javob berdi (2026-12-25); Eclipse va Mosquitto javob bermadi, zaxira sifatida qoldi.
- Yordam yo'q: maslahat, hisob, ochko, baho, savol onlayn stolda chiqmaydi (test bilan tekshiriladi).

## VERIFIED (avtomatik tekshirilgan)
- Qoidalar: eski 10 ta test va ko'rinish testlari; 3000 raundda 120 ochko saqlanadi.
- Onlayn yadro: 35% xabar yo'qolishi, uzilish, istalgan joyda qayta ishga tushish, uchinchi odam, aldamoqchi bo'lgan mezbon, buzuq xabarlar.
- Haqiqiy server dasturi (mosquitto) orqali ikki mijoz: TCP va WebSocket.
- Ochiq serverlar GitHub kompyuteridan (`internet` ishi, har build'da): natija logda "JONLI" qatorlarida.
- Ekranlar (Robolectric, telefonsiz): kod olish, kutish, o'yin, so'z yuborish, internet uzilishi, raund oxiri, kozelgacha o'yin, chiqish; bot bilan 2, 3, 4 kishi va 2 ga 2; hamma mashq turi; sozlamalar.
- Karta harakati: 24 ta to'liq o'yinda harakatdan keyingi stol haqiqiy holatga aynan teng, ko'rinmasligi kerak bo'lgan karta stolda yo'q.
- Do'stga yuborish: kod matnida havola yo'q, "Ilovani yuborish" o'rnatilgan APK'ning aynan o'zini beradi.
- Eski bazadan (1-versiya) yangilanish, zaxira va tiklash, yangilovchi (kichik server bilan), ranglar farqi kamida 4,5:1.

## IMPLEMENTED-UNVERIFIED (haqiqiy telefonda sinalmagan)
- Ikki haqiqiy telefon, mobil internet va Wi-Fi orqali o'yin; ovoz va tebranish; fon xizmati turli telefonlarda.
- So'ramasdan o'rnatiladigan yangilanish.

## NOT-IMPLEMENTED
- Bot bilan o'yin o'rtasida chiqilsa, raund saqlanmaydi (natijalar saqlanadi).
- Internetda 3-4 kishi, tasodifiy raqib, ovozli aloqa.

## Rasmlar va shriftlar
- `tools/art/gen.py` kartalar, echki, ikonkalar (Phosphor, MIT), shriftlar (Commissioner, Caveat — OFL) va ovozlarni yasaydi. Hammasi shu yerda chizilgan yoki ochiq litsenziyali.
