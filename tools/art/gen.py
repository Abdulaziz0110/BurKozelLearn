#!/usr/bin/env python3
"""Rasm, ikonka, shrift va ovozlarni yasaydi. Ishlatish: python3 tools/art/gen.py PHOSPHOR_PAPKASI SHRIFT_PAPKASI
PHOSPHOR_PAPKASI: npm pack @phosphor-icons/core ichidagi "assets"; SHRIFT_PAPKASI: commissioner_*.ttf va caveat_700.ttf."""
import math, os, re, struct, sys, wave
sys.path.insert(0, os.path.dirname(__file__))
import cards, goat
import numpy as np
from fontTools import subset
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.svgLib.path import parse_path
from fontTools.ttLib import TTFont

ROOT = os.path.join(os.path.dirname(__file__), "..", "..", "app", "src", "main")
RES = os.path.join(ROOT, "res")

ICONS = dict(cards="cards-three:fill", learn="graduation-cap:fill", gear="gear-six:bold", back="arrow-left:bold",
    lock="lock-simple:fill", check="check-circle:fill", play="play:fill", star="star:fill", close="x:bold", share="share-network:bold", copy="copy:bold",
    paste="clipboard-text:bold", offline="wifi-slash:bold", smile="smiley:bold", bulb="lightbulb:fill", eye="eye:fill",
    notebook="notebook:fill", book="book-open-text:fill", bolt="lightning:fill", users="users:fill",     download="download-simple:bold", warning="warning:fill", sound="speaker-high:bold", mute="speaker-slash:bold",
    vibrate="vibrate:bold", backspace="backspace:bold", shield="shield-check:fill", question="question:fill", right="caret-right:bold",
    down="caret-down:bold", bug="bug:bold", sliders="sliders-horizontal:bold", wrong="x-circle:fill", moon="moon:fill", pencil="pencil-simple:bold", timer="hourglass-medium:fill",
    robot="robot:fill", user="user:fill", chair="armchair:bold", wifi="wifi-high:bold", undo="arrow-counter-clockwise:bold")

def curves(d):
    """Yoylar egri chiziqqa aylanadi: Android yoyni ba'zan begona chiziq bilan chizadi."""
    pen = SVGPathPen(None, ntos=lambda v: f"{v:.2f}".rstrip("0").rstrip("."))
    parse_path(d, pen)
    return pen.getCommands()

def icons(assets):
    d = os.path.join(RES, "drawable"); os.makedirs(d, exist_ok=True)
    for f in os.listdir(d):
        if f.startswith("ic_") and "launcher" not in f: os.remove(os.path.join(d, f))
    for name, src in ICONS.items():
        n, w = src.split(":")
        svg = open(f"{assets}/{w}/{n}-{w}.svg").read()
        paths = [curves(p) for p in re.findall(r'<path[^>]*\sd="([^"]+)"', svg)]
        assert paths and "<rect" not in svg.replace('<rect width="256" height="256" fill="none"/>', "") and "<circle" not in svg, (name, svg[:300])
        body = "".join(f'    <path android:fillColor="#FF000000" android:pathData="{p}" />\n' for p in paths)
        mirror = ""
        open(f"{d}/ic_{name}.xml", "w").write(f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="256" android:viewportHeight="256"{mirror}>\n{body}</vector>\n')

def launcher():
    """Belgi: anor fonda oq karta, ustida ruchka bilan chizilgan echki boshi."""
    strokes = [p for g in goat.GOAT[:2] for p in g]
    def group(color, width):
        return "".join(f'        <path android:pathData="{p}" android:strokeColor="{color}" android:strokeWidth="{width}" android:strokeLineCap="round" android:strokeLineJoin="round" />\n' for p in strokes)
    card = '    <group android:rotation="-7" android:pivotX="54" android:pivotY="54">\n        <path android:fillColor="#F2A81D" android:pathData="M41.5 27 H72.5 A5 5 0 0 1 77.5 32 V80 A5 5 0 0 1 72.5 85 H41.5 A5 5 0 0 1 36.5 80 V32 A5 5 0 0 1 41.5 27 Z" />\n        <path android:fillColor="#FFFFFF" android:pathData="M37.5 24 H70.5 A5 5 0 0 1 75.5 29 V79 A5 5 0 0 1 70.5 84 H37.5 A5 5 0 0 1 32.5 79 V29 A5 5 0 0 1 37.5 24 Z" />\n    </group>\n'
    g = '    <group android:translateX="24.5" android:translateY="22" android:scaleX="0.40" android:scaleY="0.40">\n'
    head = '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
    open(f"{RES}/drawable/ic_launcher_foreground.xml", "w").write(head + card + g + group("#FF2B4BC7", 6.4) + "    </group>\n</vector>\n")
    open(f"{RES}/drawable/ic_launcher_mono.xml", "w").write(head + g + group("#FF000000", 7.5) + "    </group>\n</vector>\n")
    open(f"{RES}/drawable/ic_note_goat.xml", "w").write('<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="108" android:viewportHeight="108">\n    <group android:translateX="-22" android:translateY="-12" android:scaleX="0.95" android:scaleY="0.95">\n' + group("#FFFFFFFF", 9) + "    </group>\n</vector>\n")

def kotlin():
    q = lambda s: '"' + s + '"'
    o = ["package uz.burkozel.pro.ui.look\n", "// tools/art/gen.py yasagan, qo'lda o'zgartirilmaydi.\n", "/** Suits (spade, club, diamond, heart) in a box of 100 x 100, court figures and the goat of the penalty sheet. */", "internal object ArtData {"]
    o.append("    val SUITS = arrayOf(\n" + "".join(f"        {q(cards.SUIT[s])},\n" for s in ("spade", "club", "diamond", "heart")) + "    )\n")
    for n, k in (("KING", "K"), ("QUEEN", "D"), ("JACK", "V")):
        o.append(f"    /** Pairs of role and path; a number after the role means a line of that width. */\n    val {n} = arrayOf(\n" + "".join(f"        {q(r)}, {q(d)},\n" for d, r in cards.COURT[k]) + "    )\n")
    o.append("    /** Lozenges of the card back from the largest to the smallest, centre at 0. */\n    val LOZENGES = arrayOf(\n" + "".join(f"        {q(cards.loz(0, 0, w, h, 6))},\n" for w, h in ((41, 58), (34, 48), (25, 36), (17, 25), (9, 14))) + "    )\n")
    o.append("    /** Six parts of the goat, a box of 240 x 190. */\n    val GOAT = arrayOf(\n" + "".join("        arrayOf(" + ", ".join(q(p) for p in g) + "),\n" for g in goat.GOAT) + "    )\n}")
    d = os.path.join(ROOT, "java/uz/burkozel/pro/ui/look"); os.makedirs(d, exist_ok=True)
    open(f"{d}/ArtData.kt", "w").write("\n".join(o) + "\n")

def fonts(src):
    d = os.path.join(RES, "font"); os.makedirs(d, exist_ok=True)
    text = "".join(map(chr, list(range(0x20, 0x7F)) + list(range(0xA0, 0x180)) + list(range(0x400, 0x500)))) + "–—‘’‚“”„•…‰‹›€→←↑↓−×·≈≤≥ʻʼ№"
    for n in ("commissioner_400", "commissioner_600", "commissioner_800", "caveat_700"):
        f = TTFont(f"{src}/{n}.ttf")
        opt = subset.Options(); opt.layout_features = ["kern", "liga", "tnum", "mark", "mkmk", "ccmp", "locl"]; opt.name_IDs = [0, 1, 2, 3, 4, 5, 6, 13, 14]
        s = subset.Subsetter(opt); s.populate(text=text); s.subset(f); f.save(f"{d}/{n}.ttf")
        print(n, os.path.getsize(f"{d}/{n}.ttf"))

RATE = 22050
def sound(name, x):
    d = os.path.join(RES, "raw"); os.makedirs(d, exist_ok=True)
    x = np.asarray(x); x = x / max(1e-9, np.abs(x).max()) * 0.85
    fade = min(len(x) // 4, 200); x[-fade:] *= np.linspace(1, 0, fade)
    with wave.open(f"{d}/{name}.wav", "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE); w.writeframes((x * 32767).astype("<i2").tobytes())

def sounds():
    rnd = np.random.default_rng(7)
    def t(s): return np.arange(int(RATE * s)) / RATE
    def band(n, lo, hi):
        f = np.fft.rfft(rnd.standard_normal(n)); fr = np.fft.rfftfreq(n, 1 / RATE)
        f *= np.exp(-((np.log(np.maximum(fr, 1)) - math.log(math.sqrt(lo * hi))) / (math.log(hi / lo) / 2)) ** 2); y = np.fft.irfft(f, n); return y / np.abs(y).max()
    # karta stolga: qisqa shitirlash va yumshoq urilish
    a = t(.13); sound("s_place", band(len(a), 1500, 7000) * np.exp(-a * 60) * .7 + np.sin(2 * np.pi * 130 * a * np.exp(-a * 6)) * np.exp(-a * 45))
    a = t(.10); sound("s_deal", band(len(a), 2500, 9000) * np.minimum(a * 80, 1) * np.exp(-a * 42))
    a = t(.30); sound("s_take", band(len(a), 900, 5000) * np.sin(np.pi * np.minimum(a / .3, 1)) ** 2 * (1 + .5 * np.sin(2 * np.pi * 38 * a)))
    a = t(.05); sound("s_pick", band(len(a), 3000, 9000) * np.exp(-a * 110))
    def bell(f, s): b = t(s); return np.sin(2 * np.pi * f * b) * np.exp(-b * 5) + .35 * np.sin(2 * np.pi * f * 2.01 * b) * np.exp(-b * 9) + .15 * np.sin(2 * np.pi * f * 3.02 * b) * np.exp(-b * 14)
    def seq(notes, step, s):
        n = np.zeros(int(RATE * (step * (len(notes) - 1) + s)) + 1)
        for i, f in enumerate(notes): b = bell(f, s); k = int(RATE * step * i); n[k:k + len(b)] += b
        return n
    sound("s_trump", seq([659, 988], .11, .7)); sound("s_win", seq([523, 659, 784, 1047], .11, .8)); sound("s_turn", seq([784], .1, .35)); sound("s_react", seq([1175, 1568], .06, .25))
    # echki ovozi: titraydigan "me-e"
    a = t(.85); vib = 1 + .035 * np.sin(2 * np.pi * 11 * a); ph = 2 * np.pi * np.cumsum(330 * vib * (1 - .12 * a)) / RATE
    src = sum(np.sin(k * ph) / k for k in range(1, 22)); f = np.fft.rfft(src); fr = np.fft.rfftfreq(len(src), 1 / RATE)
    form = sum(g * np.exp(-((fr - c) / w) ** 2) for c, w, g in ((620, 130, 1), (1750, 260, .8), (2700, 350, .35))) + .04
    y = np.fft.irfft(f * form, len(src)); am = .55 + .45 * np.abs(np.sin(np.pi * 8.5 * a)); env = np.minimum(a * 18, 1) * np.minimum((.85 - a) * 7, 1)
    sound("s_goat", y * am * env)

if __name__ == "__main__":
    icons(sys.argv[1]); launcher(); kotlin(); fonts(sys.argv[2]); sounds()
