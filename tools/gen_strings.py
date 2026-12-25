#!/usr/bin/env python3
"""Generates app/src/main/res/values/strings.xml from the texts below.
Write texts naturally: apostrophes and quotes are escaped automatically.
Strings with arguments use %1$d / %1$s; a literal percent sign there must be written as %%.
Strings without arguments must not contain % at all (write 'foiz')."""
import re, sys, os

S = {}
A = {}

A['rank_labels'] = ['6', '7', '8', '9', 'V', 'D', 'K', '10', 'T']
A['suit_symbols'] = ['♠', '♣', '♦', '♥']
A['suit_names'] = ['pika', 'chillak', "g'isht", 'chervi']
A['player_names'] = ['Siz', 'Bot 1', 'Bot 2', 'Bot 3']

S['app_name'] = 'Burkozel Pro'
S['partner_name'] = 'Sherik'
S['back'] = 'Orqaga'
S['erase'] = "O'chirish"
S['close'] = 'Yopish'
S['next'] = 'Davom'
S['retry'] = 'Qaytadan'
S['yes'] = 'Ha'
S['no'] = "Yo'q"
S['dash'] = '—'
S['answer_placeholder'] = 'Javobni kiriting'
S['answer_ok'] = 'Javob'
S['answer_correct'] = "To'g'ri!"
S['answer_wrong'] = "Noto'g'ri. To'g'ri javob: %1$s"
S['none_left'] = 'hammasi chiqib bo\'lgan'
S['question_title'] = 'SAVOL (miyada hisoblang)'
S['select_cards_hint'] = 'Kartalarni bosib belgilang, keyin Javob.'
S['beats_attack'] = 'Yurilgan kartalar:'
S['beats_defence'] = 'Javob kartalari:'
S['percent_value'] = '%1$d%%'
S['range_percent'] = '%1$d–%2$d%%'

# ---------------------------------------------------------------- moves and events
S['move_lead'] = '%1$s bilan yurish'
S['move_up'] = '%1$s bilan bosish'
S['move_down'] = '%1$s ni yopiq tashlash'
S['move_swap'] = 'Ochiq T ni 6 ga almashtirish'
S['move_bura'] = "Bura e'lon qilish"
S['move_line_best'] = '%1$s — eng yaxshi'
S['move_line_loss'] = '%1$s — eng yaxshidan %2$s yomon'
S['ev_lead'] = '%1$s: %2$s bilan yurdi'
S['ev_up'] = '%1$s: %2$s bilan bosdi'
S['ev_down_own'] = '%1$s: %2$s ni yopiq tashladi'
S['ev_down'] = '%1$s: %2$d ta kartani yopiq tashladi'
S['ev_swap'] = '%1$s: 6 ni ochiq T ga almashtirdi'
S['ev_bura'] = "%1$s: BURA e'lon qildi!"
S['log_swap'] = '%1$s ochiq ko\'zir T ni 6 ga almashtirdi.'
S['log_bura'] = "%1$s Bura e'lon qildi."
S['log_hidden'] = "%1$s oxirgi yashirin kartani oldi: %2$s. Ko'zir endi %3$s."

# ---------------------------------------------------------------- board
S['trump_label'] = "Ko'zir: %1$s %2$s"
S['stock_left'] = 'Kolodada: %1$d'
S['hidden_was'] = 'Yashirin karta %1$s edi (%2$s oldi)'
S['face_down'] = 'yopiq'
S['table_empty'] = "Stol bo'sh"
S['trick_taken_by'] = '%1$s oldi'
S['tracker_title'] = "Ko'rinmagan kartalar"
S['tracker_suit_line'] = '%1$s: %2$s %3$s'
S['trump_mark'] = "(ko'zir)"
S['tracker_hidden_points'] = "Ko'rinmagan kartalardagi ochko: %1$d"
S['tracker_trump_stay'] = "Ko'zir o'zgarmasligi ehtimoli: %1$d%%"
S['tracker_opp_line'] = "%1$s: ko'zir bor %2$d%%, T ko'zir %3$d%%, 10 ko'zir %4$d%%"
S['score_title'] = "Ko'ringan ochkolar"
S['score_line'] = '%1$s: %2$d'
S['score_line_buried'] = '%1$s: %2$d + %3$d ta yopiq karta'

# ---------------------------------------------------------------- home
S['pro_path'] = "Pro yo'li: %1$d / %2$d qadam"
S['pro_reached'] = 'PRO darajasi: barcha qadamlar topshirildi!'
S['home_intro'] = ("Qadamlarni ketma-ket o'ting: avval dars, keyin mashq, keyin o'yin. "
                   "Har bosqichda yordam kamayadi va oxirida hammasini miyada hisoblaysiz.")
S['daily_title'] = 'Kunlik mashq'
S['free_title'] = "Erkin o'yin"
S['stats_title'] = 'Statistika'
S['rules_title'] = 'Qoidalar'
S['settings_title'] = 'Sozlamalar'
S['level_title_fmt'] = '%1$d-bosqich. %2$s'
S['step_title_fmt'] = '%1$s · %2$s'
S['lesson_done'] = "O'qidim, davom etaman"

# ---------------------------------------------------------------- levels
L = [
    ('Kartalar va ochkolar', 'Ochko qiymatlari va kim kimni bosadi'),
    ("Birinchi o'yin", "To'liq yordam bilan o'ynab ko'ring"),
    ('Ochko sanash', "O'zingiz va raqib ochkosini yodda tutish"),
    ('T va 10 nazorati', "120 ochkoning 84 tasi shu 8 kartada"),
    ("Ko'zir sanash va almashishi", "9 ko'zir, yashirin karta va kim uni oladi"),
    ('Ehtimollar', 'Raqib bosa oladimi: tez va aniq hisob'),
    ('Chegaralar va qaror', '30 va 60 chegarasi, eng yaxshi yurish'),
    ("Ko'milgan kartalar", "Yopiq kartalarni ko'rmasdan maksimal xulosa"),
    ("Oxirgi qism", "Koloda tugagach aniq hisob, ko'p kartali yurish"),
    ('Sheriklik', "2 ga 2 o'yin: sherik bilan ochko yig'ish"),
    ('Pro imtihon', "Yordamsiz, kuchli botga qarshi, hammasi miyada"),
]
for i, (t, sub) in enumerate(L, 1):
    S['lvl%d_title' % i] = t
    S['lvl%d_sub' % i] = sub

S['step_lesson'] = 'Dars'
S['step_points_drill'] = 'Mashq: ochko qiymatlari'
S['step_beats_drill'] = 'Mashq: bosish qoidalari'
S['step_game_helped'] = "O'yin: to'liq yordam bilan"
S['step_memory_drill'] = 'Xotira mashqi'
S['step_game_counting'] = "O'yin: ochkoni o'zingiz sanaysiz"
S['step_game_blind'] = "O'yin: hisob paneli yopiq"
S['step_hidden_drill'] = 'Mashq: yashirin kartani kim oladi'
S['step_prob_drill'] = 'Mashq: ehtimollar (hisob ochiq)'
S['step_prob_memory'] = 'Mashq: ehtimollar (xotiradan)'
S['step_decision_drill'] = 'Mashq: eng yaxshi yurish'
S['step_game_strong'] = "O'yin: kuchli botga qarshi"
S['step_endgame_drill'] = 'Mashq: oxirgi qism'
S['step_game_three'] = "O'yin: 3 kishi"
S['step_game_teams'] = "O'yin: sheriklik"
S['step_exam_memory'] = 'Imtihon: xotira va ehtimol'
S['step_exam_decision'] = 'Imtihon: qarorlar'
S['step_exam_game'] = "Imtihon: 3 raund yordamsiz"
S['step_passed'] = 'Qadam topshirildi!'
S['step_failed'] = "Qadam topshirilmadi. Yana urinib ko'ring."

# ---------------------------------------------------------------- drill
S['drill_progress'] = "Savol %1$d / %2$d   ·   to'g'ri: %3$d"
S['preparing'] = 'Vaziyat tayyorlanmoqda...'
S['flash_title'] = 'Eslab qoling: %1$d / %2$d'
S['flash_hint'] = "Har bir yurishni kuzating: kim nima tashladi, kim oldi. Keyin savol beriladi va bu oyna yopiladi."
S['flash_next'] = 'Keyingisi'
S['drill_result'] = "Natija: %1$d / %2$d"
S['drill_failed'] = "Topshirish uchun kamida %1$d ta to'g'ri javob kerak."

# ---------------------------------------------------------------- questions
S['q_points_of_set'] = 'Bu kartalarda jami nechta ochko bor?'
S['q_beats'] = "Ko'zir: %1$s. Javob kartalari yurilgan kartalarning har birini bosa oladimi?"
S['q_my_points'] = "Siz (tomoningiz) olgan kartalardan ko'rgan ochkolaringiz qancha?"
S['q_opp_points'] = "%1$s olgan kartalardan siz ko'rgan ochkolar qancha?"
S['q_unseen_high'] = "Qaysi T va 10 lar hali ko'rinmagan? Qo'lingizdagilar va ochiq ko'zir karta ko'ringan hisoblanadi."
S['q_trumps_unseen'] = "Ko'zir (%1$s) kartalaridan nechtasi hali ko'rinmagan?"
S['q_hidden_points'] = "Siz ko'rmagan barcha kartalarda (raqib qo'li, koloda, yopiq tashlanganlar) jami nechta ochko bor?"
S['q_max_buried'] = "Siz olgan %1$d ta yopiq kartada ko'pi bilan nechta ochko bo'lishi mumkin?"
S['q_need_points'] = "Keyingi jarima chegarasidan o'tish uchun yana nechta ochko kerak (ko'ringan ochkolaringiz bo'yicha)?"
S['q_trump_stay'] = "Oxirgi yashirin karta ham %1$s bo'lib, ko'zir o'zgarmasligi ehtimoli qancha?"
S['q_opp_trump_prob'] = "%1$s qo'lida kamida bitta ko'zir bo'lish ehtimoli qancha?"
S['q_lead_beat_prob'] = "%1$s bilan yursangiz, %2$s uni bosa olishi ehtimoli qancha?"
S['q_best_move'] = 'Bu holatda eng yaxshi yurish qaysi?'
S['q_hidden_receiver'] = "Keyingi yurishda hamma 1 tadan karta tashlasa va %1$s yutsa, oxirgi yashirin kartani kim oladi?"

S['expl_points_of_set'] = "T=11, 10=10, K=4, D=3, V=2, 9-8-7-6=0. Jami: %1$d."
S['expl_beats_yes'] = "Har bir yurilgan karta uchun alohida karta bor: o'sha rangning kattasi yoki ko'zir."
S['expl_beats_no'] = "Kamida bitta yurilgan kartani bosadigan alohida karta yo'q: kerak bo'lgani o'sha rangning kattasi yoki ko'zir."
S['expl_points_plain'] = "Faqat ochiq olingan kartalarni qo'shing: %1$d ochko."
S['expl_points_buried'] = ("Ko'ringan ochko: %1$d. Bundan tashqari %2$d ta yopiq karta bor: ular noma'lum, "
                           "xavfsizlik uchun pastki chegara sifatida hisoblamang.")
S['expl_unseen_high'] = "Bu kartalarda hali %1$d ochko yotibdi. Har bir T va 10 chiqishi bilan uni xayolingizdagi jadvaldan o'chiring."
S['expl_trumps_unseen'] = ("9 ko'zirdan: ochiq o'ynalgan %1$d, qo'lingizda %2$d, ochiq ko'zir karta %3$d, "
                           "boshqa ma'lum joyda %4$d. Qolgan %5$d tasi ko'rinmagan.")
S['expl_hidden_points'] = "120 − siz ko'rgan ochkolar (%1$d) = %2$d. Qo'lingiz va ochiq ko'zir ham ko'ringan hisoblanadi."
S['expl_max_buried'] = "Ko'rinmagan kartalardan eng qimmat %1$d tasini qo'shing (T=11, 10=10, K=4...): %2$d. Haqiqatda odatda ancha kam bo'ladi."
S['expl_need_points'] = "Ko'ringan ochko %1$d, keyingi chegara %2$d: yana %3$d ochko kerak."
S['expl_trump_stay'] = ("Yashirin karta siz ko'rmagan %2$d kartaning istalgan biri bo'lishi mumkin. "
                        "Ulardan %1$d tasi ko'zir rangida: %1$d/%2$d ≈ %3$d%%.")
S['expl_prob'] = ("Ko'rinmagan kartalar U=%1$d, ulardan kerakli t=%2$d, raqib qo'lida noma'lum h=%3$d karta. "
                  "Tez hisob: h×t/U = %4$s ta. Aniq: 1 − C(U−t,h)/C(U,h) ≈ %5$d%%.")
S['expl_prob_known'] = "Bu karta ochiq ko'ringan va raqib qo'lida ekani aniq (masalan, ochiq ko'zir yoki yashirin kartani olgan). Ehtimol 100 foiz."
S['expl_best_move'] = ("Murabbiy har bir variantni ko'rinmagan kartalarni yuzlab marta qayta tarqatib o'ynab chiqdi. "
                       "Farq birligi: 10 = bitta jarima ochkosi.")
S['expl_hidden_receiver'] = ("Kartani avval yurishni yutgan, keyin soat strelkasi bo'yicha qolganlar bittadan oladi. "
                             "Kolodada qolgan kartalarni sanab, oxirgisi kimga tushishini toping.")

# ---------------------------------------------------------------- game
S['round_of'] = 'Raund %1$d / %2$d    Jarima: %3$s'
S['round_free'] = 'Raund %1$d    Jarima: %2$s'
S['status_counting'] = 'Natija hisoblanmoqda...'
S['status_round_over'] = 'Raund tugadi'
S['status_thinking'] = "%1$s o'ylayapti..."
S['status_respond'] = "Sizning javobingiz: %1$d ta karta tanlang. Bosa olsangiz Bosish, bo'lmasa Yopiq tashlash."
S['status_lead'] = 'Siz yurasiz: bir rangdan 1 dan %1$d tagacha karta tanlang.'
S['action_lead'] = 'Yurish'
S['action_beat'] = 'Bosish'
S['action_down'] = 'Yopiq tashlash'
S['action_swap'] = 'T ni olish (6 bilan)'
S['action_bura'] = 'BURA!'
S['action_hint'] = 'Maslahat'
S['hint_loading'] = 'Hisoblanmoqda...'
S['action_clear'] = 'Tanlovni tozalash'
S['fb_best'] = 'Zo\'r! Eng yaxshi yurish.'
S['fb_ok'] = 'Yomon emas, eng yaxshisidan %1$s past.'
S['fb_mistake'] = 'Xato: eng yaxshisidan %1$s yomon.'
S['fb_better'] = 'Yaxshiroq: %1$s'
S['hint_title'] = 'Murabbiy maslahati'
S['hint_move'] = 'Tavsiya: %1$s'
S['hint_ev'] = 'Kutilgan natija %1$s, keyingi variantdan %2$s yaxshi (%3$d ta simulyatsiya).'
S['hint_beat'] = 'Raqib(lar) bu kartalarni bosa olish ehtimoli: %1$d%%'
S['hint_table'] = 'Stoldagi ochko: %1$d'
S['hint_units'] = "Birlik: 10 = bitta jarima ochkosi, 1 = taxminan 4 ochko farqi."
S['round_result'] = 'Raund %1$d natijasi'
S['bura_by'] = "BURA: %1$s barcha qolgan kartalarni oldi"
S['result_line'] = "%1$s: %2$d ochko (siz ko'rgani %3$d), jarima +%4$d, jami %5$d"
S['session_decisions'] = "Qarorlar: %1$d, xatolar: %2$d, o'rtacha yo'qotish: %3$s"
S['session_quiz'] = "Savollar: %1$d / %2$d to'g'ri"
S['mistakes_title'] = 'Eng katta xatolar:'
S['mistake_line'] = '%1$s o\'rniga %2$s (−%3$s)'
S['kozel_is'] = "O'yin tugadi. Kozel: %1$s"
S['next_round'] = 'Keyingi raund'
S['play_again'] = "Yana o'ynash"
S['fail_quiz'] = "Savollarga to'g'ri javoblar ulushi yetarli emas."
S['fail_few'] = 'Savollar soni kam bo\'ldi: yana bir marta o\'ynang.'
S['fail_loss'] = "Qarorlarda o'rtacha yo'qotish katta: maslahat va xatolar ro'yxatini o'rganing."
S['fail_penalty'] = 'Jarimangiz raqibnikidan ko\'p bo\'ldi.'

# ---------------------------------------------------------------- stats
S['skills_title'] = "Ko'nikmalar"
S['skills_hint'] = "Ball = to'g'ri / (jami + 2). Kunlik mashq eng zaif 3 ko'nikmani beradi."
S['skill_value'] = '%1$d / %2$d · %3$d ball'
S['games_title'] = "So'nggi o'yinlar"
S['no_games'] = "Hali o'yin yo'q."
S['game_line'] = ("%1$s · %2$d kishi · jarima %3$d : %4$d · xato %5$d/%6$d · yo'qotish %7$s · savol %8$d/%9$d")
S['skill_points_of_set'] = 'Ochko qiymati'
S['skill_beats'] = 'Bosish qoidasi'
S['skill_my_points'] = 'O\'z ochkoni sanash'
S['skill_opp_points'] = 'Raqib ochkosini sanash'
S['skill_unseen_high'] = 'T va 10 nazorati'
S['skill_trumps_unseen'] = "Ko'zir sanash"
S['skill_hidden_points'] = "Ko'rinmagan ochko"
S['skill_max_buried'] = 'Yopiq kartalar chegarasi'
S['skill_need_points'] = 'Chegaragacha masofa'
S['skill_trump_stay'] = "Ko'zir almashish ehtimoli"
S['skill_opp_trump_prob'] = "Raqibda ko'zir ehtimoli"
S['skill_lead_beat_prob'] = 'Bosilish ehtimoli'
S['skill_best_move'] = 'Eng yaxshi yurish'
S['skill_hidden_receiver'] = 'Yashirin karta kimga'

# ---------------------------------------------------------------- settings
S['settings_free_note'] = "Bu sozlamalar faqat Erkin o'yin uchun. O'quv qadamlari o'z sozlamalari bilan o'tadi."
S['set_players'] = "O'yinchilar soni"
S['set_teams'] = 'Sheriklik (2 ga 2)'
S['set_bot'] = 'Botlar kuchi'
S['bot_easy'] = 'Oson'
S['bot_medium'] = "O'rta"
S['bot_strong'] = 'Kuchli'
S['set_score'] = "Ochkolarni ko'rsatish"
S['set_tracker'] = "Ko'rinmagan kartalar paneli"
S['set_hints'] = 'Maslahat tugmasi'
S['set_feedback'] = 'Har yurishdan keyin baho'
S['set_buried'] = "Yutgan o'yinchi yopiq kartalarni ko'radi"
S['set_quiz'] = "O'yin ichidagi savollar: %1$d%%"

# ---------------------------------------------------------------- long texts
S['rules_text'] = """QOIDALAR (sizning variantingiz)

Koloda 36 karta: 6, 7, 8, 9, V (valet), D (dama), K (qirol), 10, T (tuz).
Ochkolar: T = 11, 10 = 10, K = 4, D = 3, V = 2, 9–6 = 0. Jami 120 ochko.

Tarqatish: 2 yoki 3 kishida 5 tadan, 4 kishida 4 tadan karta. Qolgani yopiq koloda.
Koloda oxiridan ikkinchi karta ochiq qo'yiladi: uning rangi ko'zir. Eng oxirgi karta yopiq (yashirin).
Kim oxirgi yashirin kartani olsa, uni hammaga ko'rsatadi va ko'zir o'yin oxirigacha shu kartaning rangiga o'zgaradi.
Ochiq ko'zir karta T bo'lsa, o'sha rangning 6 siga ega o'yinchi yurish navbatida uni almashtirib olishi mumkin.

Yurish: navbatdagi o'yinchi bir rangdan 1–4 ta karta tashlaydi (eng kam kartasi bor o'yinchidan ko'p emas).
Qolganlar xuddi shuncha karta bilan javob beradi. Har bir kartani alohida bosish kerak: shu rangning kattasi yoki ko'zir bilan.
Bosa olmasa yoki xohlamasa, kartalarni yopiq tashlaydi: ularni hech kim ko'rmaydi.
Eng kuchli javob bergan o'yinchi stoldagi barcha kartalarni oladi va keyingi yurishni qiladi.
Kartalar yutgandan boshlab navbat bilan bittadan olinadi, hamma qo'li to'lguncha.

BURA: qo'lida 4 ta ko'zir bo'lgan o'yinchi o'z yurish navbatida Bura e'lon qiladi va raundni yutadi: qolgan barcha kartalar unga o'tadi.

Raund oxirida: 0 ochko — 6 jarima, 30 dan kam — 4, 60 dan kam — 2, 60 va undan ko'p — jarima yo'q.
12 jarima to'plagan o'yinchi KOZEL bo'ladi. 4 kishi yakka yoki 2 ga 2 sheriklikda o'ynashi mumkin."""

S['secrets_title'] = 'Pro sirlari'
S['secrets_text'] = """1. 120 ochkoning 84 tasi 8 ta kartada: 4 ta T va 4 ta 10. O'yin aslida shu kartalar uchun.
2. Ko'proq olish emas, chegaradan o'tish muhim: 0, 30, 60. 2 kishida 61 ochko raqibga 2 jarima beradi, 91 ochko — 4.
3. Ko'zir taxminan 77 foiz ehtimol bilan almashadi (boshida 35 noma'lum kartadan faqat 8 tasi eski ko'zir rangida). Eski ko'zirni koloda tugaguncha ishlating.
4. 2 kishida kolodani tugatgan yurishni YUTQAZGAN yashirin kartani oladi va u albatta yangi ko'zir bo'ladi.
5. Raqib bosa olishi: kerakli kartalar t, ko'rinmaganlar U, raqib qo'lida h: tez hisob h×t/U. 1 dan katta bo'lsa — ehtimol yuqori.
6. 0 ochkoli karta bilan yurish xavfsiz: raqib uni ko'zir bilan bossa, 0 ochko uchun ko'zir sarflaydi.
7. Bir nechta karta bilan yurish raqibni har birini bosishga majbur qiladi — bosish ehtimoli keskin tushadi.
8. Ko'zir bilan faqat stolda 10+ ochko bo'lsa yoki oxirida bosing. Yopiq tashlashda T va 10 ni hech qachon bermang.
9. Ko'rinmagan ochko = 120 − ko'rganlaringiz. Bu son yopiq kartalarni ko'rmasangiz ham doim aniq.
10. Raqib stolda 10+ ochko bo'lsa ham bosmay yopiq tashlasa, unda bosadigan karta (ayniqsa ko'zir) yo'qligi ehtimoli yuqori."""

S['lesson_cards'] = """KARTALAR VA OCHKOLAR

Burkozelda 36 karta bor. Har bir rangda 9 ta: 6, 7, 8, 9, V, D, K, 10, T.

Ochkolar:
T (tuz) = 11
10 = 10
K = 4
D = 3
V = 2
9, 8, 7, 6 = 0

Jami 120 ochko. Eng muhim fakt: 4 ta T va 4 ta 10 = 84 ochko, ya'ni hammasining 70 foizi. K, D, V hammasi birga atigi 36 ochko.

Tez qo'shish usuli: T+10 = 21, K+D+V = 9. Bir rangning hamma ochkosi 30. Ko'p kartani qo'shganda avval T va 10 larni, keyin mayda kartalarni qo'shing.

Kim kimni bosadi:
• Bir xil rangda kattasi kichigini bosadi (tartib: 6 < 7 < 8 < 9 < V < D < K < 10 < T).
• Ko'zir har qanday boshqa rangni bosadi.
• Boshqa rangdagi oddiy karta hech qachon bosmaydi.

Bir necha karta bilan yurilsa, HAR BIR kartaga alohida bosuvchi karta kerak. Masalan, 7 va T pika yurilgan, ko'zir chervi: 8 pika 7 ni bosadi, 6 chervi T ni bosadi — demak bosa olasiz. 8 pika va 6 chillak bilan esa bosa olmaysiz.

Keyingi mashqlarda bu qoidalarni avtomatik darajaga yetkazamiz: ochkoni ko'rib turib bir soniyada ayting."""

S['lesson_flow'] = """O'YIN QANDAY KECHADI

1. Tarqatish: 2–3 kishida 5 tadan, 4 kishida 4 tadan. Kolodaning oxiridan ikkinchi kartasi ochiq: u ko'zir rangini bildiradi. Eng oxirgi karta yashirin.
2. Yurish: bir rangdan 1–4 ta karta tashlaysiz (eng kam kartasi bor o'yinchidan ko'p emas).
3. Javob: boshqalar xuddi shuncha karta beradi. Bosa olsa ochiq bosadi, bo'lmasa yopiq tashlaydi.
4. Eng kuchli javob bergan hamma kartani oladi va yangi yurishni boshlaydi.
5. Koloda: yutgan birinchi bo'lib, keyin navbat bilan hamma bittadan karta olib qo'lini to'ldiradi.
6. Yashirin karta: kim oxirgi yashirin kartani olsa, ko'zir uning rangiga o'zgaradi.
7. Ochiq ko'zir karta T bo'lsa, o'sha rangning 6 si bilan almashtirib olish mumkin — har doim foydali.
8. BURA: qo'lingizda 4 ta ko'zir bo'lsa va yurish navbati sizda bo'lsa — raund sizniki.
9. Raund oxirida ochko sanaladi: 0 — 6 jarima, 30 dan kam — 4, 60 dan kam — 2. 12 jarima — kozel.

Bu o'yinda to'liq yordam bor:
• Ochkolar va ko'rinmagan kartalar paneli ochiq.
• Maslahat tugmasi eng yaxshi yurishni ko'rsatadi va nima uchunligini aytadi.
• Har yurishdan keyin murabbiy baho beradi: eng yaxshidan qancha yomon bo'lganini.

Maqsad: qoidalarni qo'lda his qilish. Maslahatni ko'p ishlating, har bir bahoni o'qing."""

S['lesson_counting'] = """OCHKO SANASH: HAMMASI MIYADA

Pro o'yinchi har lahzada ikki sonni biladi: o'z ochkosi va raqib ochkosi.

Usul:
1. Har yurish tugaganda faqat bitta qo'shish qiling: kim oldi va ochiq kartalarda nechta ochko.
2. Sonni ichingizda takrorlang: masalan, menda 23, raqibda 31.
3. Katta kartalarni birinchi qo'shing: T va 10 — taxminan 10 dan. Keyin K, D, V.
4. Yopiq tashlangan kartalarni hisobga qo'shmang — ularni ko'rmaysiz. Faqat nechta ekanini eslab qoling.

Tekshirish usuli (2 kishida): menda + raqibda + ko'rinmagan = 120. Ko'rinmagan ochkoni alohida bilib olsangiz, xatoni o'zingiz topasiz.

Nima uchun kerak? Chunki jarima chegaralarda o'zgaradi: 0, 30, 60. 28 ochkoli o'yinchi uchun bitta K juda qimmat, 45 ochkolik uchun esa deyarli foydasiz.

Bu bosqichda ochko paneli yopiq. O'yin davomida murabbiy kutilmaganda so'raydi: sizda nechta, raqibda nechta, chegaragacha nechta qoldi. 75 foiz to'g'ri javob — o'tish sharti."""

S['lesson_high'] = """T VA 10 NAZORATI

8 ta karta (4 ta T va 4 ta 10) 84 ochkoni ushlab turadi. Ularning har birini kuzatish — pro o'yinning asosi.

Xayoliy jadval usuli:
Ko'z oldingizga 4 qator (pika, chillak, g'isht, chervi) va 2 ustun (T, 10) keltiring — 8 katak.
• O'yin boshida o'z qo'lingizdagi va ochiq ko'zir kartadagi T/10 larni belgilang.
• Har bir ochiq chiqqan T yoki 10 ni darhol o'chiring.
• Yopiq tashlangan kartalarni bilmaysiz — ular jadvalda qoladi.

Undan foydalanish:
• Biror rangning T si chiqib ketgan bo'lsa, shu rangning 10 i endi eng katta karta. Raqibda ko'zir qolmagan bo'lsa, u bilan xavfsiz yuring.
• T si hali chiqmagan rangning 10 i bilan yurish xavfli — 10 ochkoni berib qo'yishingiz mumkin.
• Hali ko'rinmagan T/10 lar soni oxirgi yurishlarda qancha ochko o'ynalishini ko'rsatadi.

Mashqda yurishlar birin-ketin ko'rsatiladi, keyin yashiriladi: qaysi T va 10 lar hali chiqmaganini belgilaysiz."""

S['lesson_trump'] = """KO'ZIR SANASH VA KO'ZIR ALMASHISHI

Ko'zir 9 ta. Ko'rinmagan ko'zirlar = 9 − ochiq o'ynalganlar − qo'lingizdagilar − ochiq ko'zir karta.

Eng katta sir — ko'zir almashadi:
Oxirgi yashirin karta ochilganda ko'zir uning rangiga o'tadi. Boshida 35 ta noma'lum kartaning faqat 8 tasi eski ko'zir rangida, demak ko'zir saqlanib qolish ehtimoli 8/35 ≈ 23 foiz. 77 foiz holatda eski ko'zir oddiy kartaga aylanadi!

O'yin davomida aniqroq: ehtimol = ko'rinmagan ko'zir rangidagi kartalar / barcha ko'rinmagan kartalar.

Xulosalar:
• Eski ko'zirlarni koloda tugaguncha ishlating — keyin ular qadrsizlanishi mumkin.
• Qaysi rangdan eng ko'p karta ko'rinmagan bo'lsa, yangi ko'zir o'sha rang bo'lishi ehtimoli eng katta.
• Yashirin karta HAR DOIM yangi ko'zir. Uni olgan o'yinchi kafolatlangan ko'zirga ega.

Yashirin kartani kim oladi?
Kartani yutgan birinchi, keyin navbat bilan hamma bittadan oladi. 2 kishida kolodada doim juft son qoladi, shuning uchun kolodani tugatgan yurishni YUTQAZGAN yashirin kartani oladi. 3–4 kishida qolgan kartalarni sanab chiqing: kim oxirgisini oladi.

Taktika: kolodani tugatadigan yurishni arzon kartada ataylab yutqazish ko'pincha foydali."""

S['lesson_prob'] = """EHTIMOLLAR: RAQIB BOSA OLADIMI?

Uchta son kerak:
U — siz ko'rmagan kartalar soni (raqiblar qo'li, koloda, yopiq tashlanganlar).
t — ulardan sizga "xavfli" bo'lganlari (masalan, kartangizni bosadiganlari: shu rangning kattalari + ko'zirlar).
h — raqib qo'lidagi noma'lum kartalar soni.

Tez hisob (miyada): h × t / U = raqibdagi xavfli kartalarning o'rtacha soni.
• 0,5 atrofida → taxminan 40 foiz
• 1 atrofida → taxminan 65 foiz
• 1,5 atrofida → taxminan 80 foiz
• 2 va undan ko'p → 90 foizdan yuqori

Aniq formula: kamida bitta bo'lish ehtimoli = 1 − C(U−t, h) / C(U, h).
Miyada: "birorta ham yo'q" ehtimoli = (U−t)/U × (U−t−1)/(U−1) × ... (h marta). Keyin 1 dan ayiring.

Misol: kartangizni 9 ta karta bosadi, ko'rinmaganlar 25 ta, raqibda 5 ta karta. Tez hisob: 5×9/25 = 1,8 → 85–90 foiz. Aniq: 1 − (16×15×14×13×12)/(25×24×23×22×21) ≈ 92 foiz.

Ko'milgan kartalardan xulosa:
Raqib stolda 10+ ochko turgan bo'lsa ham bosmasdan yopiq tashladi — demak unda bosadigan karta yo'q bo'lishi ehtimoli juda yuqori. Ayniqsa oddiy karta bilan bosish mumkin bo'lsa, u albatta bosgan bo'lardi. Bu ma'lumotni ham hisobga oling: murabbiy va kuchli botlar shunday qiladi.

Mashqning birinchi qismida hisob paneli ochiq — U, t ni o'zingiz sanaysiz. Ikkinchi qismida hammasi xotiradan."""

S['lesson_decisions'] = """CHEGARALAR VA QAROR QABUL QILISH

Jarima: 0 ochko — 6, 1–29 — 4, 30–59 — 2, 60+ — 0.
2 kishida: 61 ochko raqibni 60 dan pastga tushiradi (2 jarima), 91 ochko — 30 dan pastga (4 jarima).
45 dan 55 ga chiqish foydasiz, 58 dan 61 ga chiqish esa juda qimmat.

Har yurishdan oldin 5 savol:
1. Mening va raqibning ochkosi chegaraga qanchalik yaqin?
2. Qaysi T va 10 lar hali chiqmagan?
3. Raqibda ko'zir bo'lish ehtimoli qancha?
4. Kolodada nechta karta qoldi, yashirin kartani kim oladi?
5. Yutqazsam qancha beraman, yutsam qancha olaman?

Asosiy qoidalar:
• Boshida 0 ochkoli kartalar bilan yuring — raqib ko'zirini sarflasin.
• Ko'zirsiz bosa olsangiz, deyarli doim bosing.
• Ko'zir bilan faqat stolda 10+ ochko bo'lsa yoki oxirgi qismda bosing.
• Yopiq tashlaganda faqat 0 ochkoli kartalarni bering.
• T va 10 larni bir rangdagi juftlik bilan yurish uchun saqlang.

Murabbiy bahosi birligi: 10 = bitta jarima ochkosi, 1 = taxminan 4 ochko farqi. 1,5 dan kam yo'qotish — to'g'ri yurish hisoblanadi."""

S['lesson_buried'] = """KO'MILGAN (YOPIQ) KARTALAR: KO'RMASDAN MAKSIMAL XULOSA

Yopiq tashlangan kartalarni hech kim ko'rmaydi. Ba'zan ko'rmay ham qolasiz. Pro o'yinchi baribir eng ko'p ma'lumotni oladi:

1. Ko'rinmagan ochko har doim aniq: 120 − siz ko'rgan barcha ochkolar (o'ynalgan ochiq kartalar, qo'lingiz, ochiq ko'zir). Yopiq kartalar qayerda bo'lsa ham shu songa kiradi.

2. O'z uyumingiz: ko'ringan ochko + N ta yopiq karta.
• Pastki chegara: faqat ko'ringan ochko (yopiqlarda 0 bo'lishi mumkin).
• Yuqori chegara: ko'rinmagan kartalardan eng qimmat N tasining yig'indisi.
• Odatda o'yinchilar eng arzon kartani ko'madi, shuning uchun haqiqat pastki chegaraga yaqin.

3. Xavfsizlik qoidasi: "chegaradan o'tdimmi?" degan savolga pastki chegara bilan javob bering. "Raqib o'tishi mumkinmi?" degan savolga yuqori chegara bilan.

4. 2 kishida raqib ochkosi = 120 − sizning haqiqiy ochkoingiz. Demak raqib ko'pi bilan 120 − ko'ringan ochkoingiz oladi.

5. Ko'mish ham ma'lumot: stolda 10+ ochko bo'lganda raqib bosmasdan ko'mdi — unda ko'zir yoki kattaroq karta yo'q bo'lishi ehtimoli yuqori.

6. O'zingiz ko'mgan kartalarni eslab qoling: ular ko'rinmaganlar ro'yxatidan chiqadi."""

S['lesson_endgame'] = """OXIRGI QISM VA KO'P KARTALI YURISH

Koloda tugagach yangi karta kelmaydi. Ko'rinmagan kartalar faqat raqiblar qo'lida yoki yopiq uyumlarda. Raqib qo'lida nechta karta borligini aniq bilasiz — bu hisobni ancha aniqlashtiradi.

Ko'p kartali yurish:
• Raqib HAR BIR kartani alohida bosishi kerak. Bitta kartani bosish 60 foiz bo'lsa, ikkitasini bosish ko'pincha 25–35 foizga tushadi.
• T va 10 ni bir rangdagi kichik karta bilan juft qilib yuring — ikkalasini ham olib qolish ehtimoli oshadi.
• Raqibda bir rang tugaganini bilsangiz (u o'sha rangga ko'zir bilan javob bergan), shu rangdan juftlik bilan yurib uning ko'zirlarini tugating.

Oxirgi qism tartibi:
1. Kimda nechta ko'zir qolganini hisoblang.
2. Ko'zirlaringiz ko'p bo'lsa, avval ko'zir bilan yurib raqib ko'zirlarini chiqaring, keyin T va 10 larni oling.
3. Ko'zirlaringiz kam bo'lsa, katta kartalarni raqib ko'zirsiz qolgan rangda yuring.
4. Oxirgi kartalarda ochko chegarasiga qarab qaror qiling: 60 ga yetish uchun qancha kerak?

3 kishida: ikki raqibning qo'llari bor, ehtimollar har biri uchun alohida. Kimdir bosa olish ehtimoli = 1 − (birinchisi bosa olmaydi) × (ikkinchisi bosa olmaydi) taxminan."""

S['lesson_teams'] = """SHERIKLIK (2 GA 2)

Sherigingiz qarshingizda o'tiradi. Ochkolar ikkalangizniki birga sanaladi, jarima ham birga.

Qoidalar:
• Sherigingiz yutayotgan bo'lsa, uni bosmang. Yopiq tashlang — lekin ochkoli kartani bering (yopiq kartalar ham uning uyumiga tushadi va ochko sifatida sanaladi).
• Raqib yutayotgan bo'lsa, oddiy yakka o'yindagidek qaror qiling.
• Sherigingiz sizdan keyin javob beradigan bo'lsa, unga imkon qoldiring: siz arzon bosing, u kerak bo'lsa kuchliroq bosadi.
• Hisob: o'zingiz va sherik olgan ochkolarni bitta son qilib yuriting.

4 kishida har kimda 4 tadan karta, shuning uchun yurishlar kalta va hisob tezroq o'zgaradi. Ko'rinmagan kartalar ikki raqib orasida taqsimlangan: har biri uchun h kichikroq."""

S['lesson_pro'] = """PRO IMTIHON

Bu bosqichda hech qanday yordam yo'q: ochko paneli, ko'rinmagan kartalar, maslahat va baho yopiq. Hammasi miyangizda.

Imtihon tarkibi:
1. Xotira va ehtimol: 6–10 yurish tez ko'rsatiladi, keyin har xil savol. 10 tadan 9 tasi to'g'ri bo'lishi kerak.
2. Qarorlar: yurishlarni eslab qolib, eng yaxshi yurishni tanlaysiz. 10 tadan 8 tasi.
3. Kuchli botga qarshi 3 raund: savollarga 85 foiz to'g'ri javob, qarorlarda o'rtacha yo'qotish 1,2 dan kam va jarimangiz raqibnikidan ko'p emas.

Pro odati — har yurishdan keyin 4 sonni yangilang:
• mening ochkoim,
• raqib ochkosi,
• ko'rinmagan T va 10 lar,
• ko'rinmagan ko'zirlar.
Har qaror oldidan: raqib bosa olish ehtimoli (h×t/U) va chegaragacha masofa.

Imtihondan keyin ham Kunlik mashqni davom ettiring: u eng zaif ko'nikmalaringizni topib beradi."""


def esc(s):
    s = s.replace('\\', '\\\\').replace("'", "\\'").replace('"', '\\"')
    s = s.replace('\n', '\\n')
    if s.startswith('@') or s.startswith('?'):
        s = '\\' + s
    return s.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')


def check(key, s):
    bad = [ch for ch in s if ch in '﻿ ​‌‍⁠']
    if bad:
        sys.exit('invisible char in ' + key)
    args = re.findall(r'%(\d+)\$([sd])', s)
    rest = re.sub(r'%(\d+)\$[sd]', '', s).replace('%%', '')
    if args:
        if '%' in rest:
            sys.exit('stray %% in formatted ' + key)
        nums = sorted(set(int(a) for a, _ in args))
        if nums != list(range(1, len(nums) + 1)):
            sys.exit('arg numbering gap in ' + key)
    else:
        if '%' in s:
            sys.exit('percent in plain string ' + key)


out = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>']
for k, v in S.items():
    check(k, v)
    attr = '' if re.search(r'%\d+\$', v) else ''
    out.append('    <string name="%s"%s>%s</string>' % (k, attr, esc(v)))
for k, items in A.items():
    out.append('    <string-array name="%s">' % k)
    for it in items:
        check(k, it)
        out.append('        <item>%s</item>' % esc(it))
    out.append('    </string-array>')
out.append('</resources>')
dst = os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'res', 'values', 'strings.xml')
with open(dst, 'w', encoding='utf-8') as f:
    f.write('\n'.join(out) + '\n')
print('strings:', len(S), 'arrays:', len(A))
