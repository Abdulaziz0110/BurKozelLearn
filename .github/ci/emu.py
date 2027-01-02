"""Installs the built APK in an Android emulator and plays with it like a person. A friend on this computer joins over the real internet.

Expects: apk/Burkozel.apk, friend.jar, old/Burkozel.apk (the released version before, optional). Pictures go to ciout/.
"""
import glob, itertools, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

OUT = 'ciout'; os.makedirs(OUT, exist_ok=True)
PKG = 'uz.burkozel.pro'; CARD = re.compile(r"^(pika|chillak|g'isht|chervi) (ikki|uch|to'rt|besh|olti|yetti|sakkiz|to'qqiz|valet|dama|qirol|o'n|tuz)$")
passed, notes = [], []


def adb(*a, wait=180):
    return subprocess.run(['adb', *a], capture_output=True, text=True, timeout=wait, errors='replace').stdout


def sh(*a):
    return adb('shell', *a)


def nodes():
    for _ in range(8):
        sh('rm', '-f', '/sdcard/u.xml'); sh('uiautomator', 'dump', '/sdcard/u.xml'); raw = sh('cat', '/sdcard/u.xml')
        try:
            return list(ET.fromstring(raw[raw.index('<?xml'):].strip()).iter('node'))
        except Exception:
            time.sleep(1)
    return []


def center(n):
    a = [int(x) for x in re.findall(r'\d+', n.get('bounds'))]
    return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2


def names(n):
    return [x for x in (n.get('text'), n.get('content-desc')) if x]


def texts(ns=None):
    return [x for n in (ns or nodes()) for x in names(n)]


def match(n, text, exact):
    return any((x == text) if exact else (text.lower() in x.lower()) for x in names(n))


def shot(name):
    with open('%s/%s.png' % (OUT, name), 'wb') as f:
        f.write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)


def fail(m):
    shot('fail'); raise SystemExit('FAIL %s\n%s' % (m, texts()))


def wait(text, t=40, exact=False):
    end = time.time() + t
    while time.time() < end:
        for n in nodes():
            if match(n, text, exact):
                return n
        time.sleep(0.4)
    fail('not found: ' + text)


def touch(x, y):
    sh('input', 'tap', str(x), str(y)); time.sleep(0.7)


W, H = [int(x) for x in re.search(r'(\d+)x(\d+)', sh('wm', 'size')).groups()]


def swipe(x1, y1, x2, y2, ms=300):
    sh('input', 'swipe', *[str(int(v)) for v in (x1 * W, y1 * H, x2 * W, y2 * H)], str(ms))


def tap(text, exact=True, scroll=4):
    for i in range(scroll + 1):
        found = [n for n in nodes() if match(n, text, exact)]
        if found:
            touch(*center(found[0])); return
        swipe(.5, .7, .5, .42); time.sleep(0.6)
    fail('cannot tap: ' + text)


def back():
    sh('input', 'keyevent', 'KEYCODE_BACK'); time.sleep(0.9)


def write(text):
    sh('input', 'text', text.replace(' ', '%s').replace("'", "\\'")); time.sleep(0.6)


def need(c, m):
    if not c:
        fail(m)
    passed.append(m); print('PASS', m, flush=True)


def soft(c, m, more=''):
    (passed if c else notes).append(m); print('PASS' if c else 'NOTE', m, '|' if more else '', str(more)[:300].replace('\n', ' / '), flush=True)


def allow():
    """Android 13 and newer ask whether the application may show notifications."""
    if api >= 33:
        wait('Allow', exact=True); tap('Allow', scroll=0)


def game(name):
    """Opens the page of a game: its tile is the part that can be pressed."""
    b = button(nodes(), name) or fail('no game ' + name)
    touch(*center(b)); wait('Bot bilan')


def start():
    sh('am', 'start', '-W', '-n', PKG + '/.MainActivity'); time.sleep(1)


def hand(ns):
    return [n for n in ns if n.get('clickable') == 'true' and CARD.match(n.get('content-desc') or '')]


def cards(ns=None):
    return sorted(n.get('content-desc') for n in hand(ns or nodes()))


def button(ns, text):
    """A button that can be pressed now: the words lie inside of it."""
    for n in ns:
        if n.get('clickable') == 'true' and n.get('enabled') == 'true' and any(match(x, text, True) for x in n.iter('node')):
            return n
    return None


def move():
    """One legal move with the fingers. Returns False when it was not my turn."""
    ns = nodes(); h = hand(ns)
    if not h:
        return False
    b = button(ns, 'BURA!')
    if b is not None:
        touch(*center(b)); return True
    word = next((w for w in ('Yurish', 'Urish') if any(match(n, w, True) for n in ns)), 'Berk tashlash')
    down = set(); said = next((re.search(r'(\d) ta', x) for x in texts(ns) if re.search(r'(\d) ta (karta tanlang|berk)', x)), None); size = int(said.group(1)) if said else 1
    # one card, then pairs and more: several cards may be asked for
    for k in [size]:
        for some in itertools.combinations(range(len(h)), k):
            for i in down.symmetric_difference(some):
                corner(h[i])
            down = set(some); b = button(nodes(), word)
            if b is not None:
                touch(*center(b)); return True
    for i in down:
        corner(h[i])
    return False


def corner(n):
    """Cards lie on each other: the left upper corner is the part that can be seen."""
    a = [int(x) for x in re.findall(r'\d+', n.get('bounds'))]
    touch(a[0] + max(8, (a[2] - a[0]) // 8), a[1] + max(8, (a[3] - a[1]) // 7))


NEW = ('Yurish', 'Tashlash', 'Urish', "Qo'yish", 'Olish')
BARE = ("Bo'ldi", 'Olaman', 'Karta olish', "O'tkazib yuborish", 'Ishonaman', 'Ishonmayman!')


def dealt():
    """My cards can be touched; a round that a bura has ended at once is followed by the next one."""
    ns = nodes(); b = button(ns, 'Keyingi raund')
    if b is not None:
        touch(*center(b)); return False
    return bool(hand(ns))


def newmove():
    """One move in any of the new games."""
    ns = nodes(); h = hand(ns)
    if button(ns, 'Maslahat') is None and not any(n.get('content-desc') == 'Maslahat' and n.get('enabled') == 'true' for n in ns):
        return False
    for c in h:
        corner(c); ns = nodes(); b = next((x for x in (button(ns, w) for w in NEW) if x is not None), None)
        if b is not None:
            touch(*center(b)); ns = nodes()
            if any(match(n, 'Qaysi rangni', False) for n in ns):
                time.sleep(1); touch(*center(wait('chervi', 20, True)))
            if any(match(n, 'Nima deysiz', False) for n in ns):
                touch(*center(next(x for x in (button(ns, w) for w in '7 8 9 10 V D K T 6'.split()) if x is not None)))
            return True
        corner(c)
    b = next((x for x in (button(nodes(), w) for w in BARE) if x is not None), None)
    if b is not None:
        touch(*center(b))
    return b is not None


def play(until, what, limit=420, step=None):
    """Plays until one of the words is on the screen."""
    end = time.time() + limit; n = 0
    while time.time() < end:
        t = texts()
        if any(w in x for w in until for x in t):
            return n
        if (step or move)():
            n += 1
        else:
            time.sleep(0.5)
    fail('did not end: ' + what)


def friend(*args):
    log = open('%s/friend-%s.txt' % (OUT, args[0]), 'w+')
    p = subprocess.Popen(['java', '-jar', 'friend.jar', *args], stdout=log, stderr=subprocess.STDOUT, text=True)
    p.told = lambda: open(log.name).read()
    return p


def until(fn, t=30):
    end = time.time() + t
    while time.time() < end:
        if fn():
            return True
        time.sleep(0.5)
    return False


api = int(sh('getprop', 'ro.build.version.sdk').strip()); print('Android API', api)
try:
    sh('settings', 'put', 'global', 'hide_error_dialogs', '1'); sh('settings', 'put', 'secure', 'immersive_mode_confirmations', 'confirmed'); time.sleep(12)
    old = glob.glob('old/*.apk'); new = 'apk/Burkozel.apk'
    if old:
        print(adb('install', old[0])); start(); wait('Kod olish'); shot('00-eski')
        tap('Kod olish'); wait('Ismingiz nima?'); write('Abdulaziz'); tap('Saqlash'); allow(); wait('kutilmoqda')
        tap('Bekor qilish'); tap("O'rganish"); tap('Boshlash'); time.sleep(1); tap("O'qidim"); wait('1 / 33'); need(True, 'the old version remembers a lesson and the name')
        need('Success' in adb('install', '-r', new), 'installs over the old version')
    else:
        need('Success' in adb('install', new), 'installs')
    start()
    if old:
        wait('Nima yangi'); time.sleep(1); shot('01-yangiliklar'); need(True, 'news are shown after the update'); tap('Yaxshi')
        tap("O'rganish"); wait('1 / 33'); need(True, 'the progress is still there'); tap("O'yin")
    wait('Ishonmayman'); time.sleep(1); shot('02-boshi'); game('Burkozel')

    # a game with bots that is left and continued; questions in the middle of it are for people
    tap('Yordam'); tap("Yo'q"); tap('Yopish')
    tap("O'ynash"); need(until(dealt, 90), 'the cards are dealt'); shot('03-qol')
    for _ in range(2):
        need(until(lambda: dealt() and move(), 90), 'a move')
    need(until(dealt, 90), 'the next turn comes'); time.sleep(1); h = cards(); back(); wait('Davom ettirish'); shot('04-tugamagan')
    sh('am', 'force-stop', PKG); start(); game('Burkozel'); tap('Davom ettirish'); need(until(lambda: cards(), 60), 'the game goes on after the application has been killed'); time.sleep(1); soft(cards() == h, 'with the same cards', (h, cards())); back()

    # a table for three: a friend from the internet and a bot
    tap('3 kishi'); tap('Kod olish')
    if not old:
        wait('Ismingiz nima?'); write('Abdulaziz'); tap('Saqlash'); allow()
    wait("joy bo'sh"); time.sleep(1.5)
    code = ''.join(re.findall(r'\d', next(x for x in texts() if x.startswith('Kod: ')))); need(len(code) == 6, 'there is a code'); shot('05-kutish')
    a = friend('join', code, 'Bobur', '2'); wait('Bobur', 90); shot('06-dost-keldi'); need(True, 'a friend comes over the internet')
    tap('Botlar bilan boshlash'); need(until(lambda: cards() or any('o\'ylayapti' in x for x in texts()), 90), 'the game with a friend and a bot begins'); shot('07-oyin')
    play(['Keyingi raund', "Yana o'ynash"], 'online round'); time.sleep(3); shot('08-raund'); need(until(lambda: 'halol true' in a.told(), 15), 'the friend has checked the cards')
    sh('input', 'keyevent', 'KEYCODE_HOME'); time.sleep(3); need('Burkozel' in sh('dumpsys', 'notification', '--noredact') or PKG in sh('dumpsys', 'notification'), 'the game stays alive behind another application'); start()
    tap('Keyingi raund' if any('Keyingi raund' in x for x in texts()) else "Yana o'ynash"); play(['Keyingi raund', "Yana o'ynash", 'chiqdi'], 'second round'); shot('09-ikkinchi')
    need(until(lambda: 'KETDI' in a.told(), 60), 'the friend has played two rounds'); need(until(lambda: any('chiqdi' in x for x in texts()), 60), 'the screen says that the friend has left'); shot('10-ketdi'); tap('Bosh sahifa')

    # the new games with bots: a round of each
    for name in ('Durak', '108', 'Pirra', "To'qqizlik", 'Ishonmayman'):
        game(name); tap("O'ynash"); need(until(newmove, 60), name + ' begins'); shot('30-' + re.sub('[^a-zA-Z0-9]', '', name))
        for _ in range(4):
            if any('Keyingi raund' in x or "Yana o'ynash" in x for x in texts()):
                break
            need(until(lambda: newmove() or any('Keyingi raund' in x or "Yana o'ynash" in x for x in texts()), 90), name + ' goes on')
        shot('31-' + re.sub('[^a-zA-Z0-9]', '', name)); back(); wait('Bot bilan'); back(); wait('Ishonmayman')

    # the other way: the friend has the code
    b = friend('host', 'Sardor', '2', '1'); need(until(lambda: 'KOD ' in b.told(), 30), 'the friend has a code'); code = re.search(r'KOD (\d{6})', b.told()).group(1)
    tap('Kod yozish')
    for d in code:
        # the same digit may already stand in the code above the keys
        touch(*center(button(nodes(), d) or fail('no key ' + d)))
    shot('11-kod'); tap('Kirish'); need(until(lambda: 'PLAYING' in b.told(), 90), 'the phone joins by the code'); play(['Keyingi raund', "Yana o'ynash", 'chiqdi'], 'guest round'); time.sleep(1); shot('12-mehmon'); need(until(lambda: any('chiqdi' in x for x in texts()), 60), 'the host has left'); tap('Bosh sahifa')

    # pictures
    sh('cmd', 'uimode', 'night', 'yes'); time.sleep(2); start(); time.sleep(1); shot('20-qorongi'); tap('Natijalar'); time.sleep(1); shot('21-natijalar'); tap("O'yin")
    sh('settings', 'put', 'system', 'font_scale', '1.3'); time.sleep(3); start(); time.sleep(1); shot('22-katta'); sh('settings', 'put', 'system', 'font_scale', '1.0'); sh('cmd', 'uimode', 'night', 'no'); time.sleep(2)
    start(); sh('svc', 'wifi', 'disable'); sh('svc', 'data', 'disable'); time.sleep(3); game('Burkozel'); tap('2 kishi'); tap('Kod olish'); wait("Internet yo'q", 40); shot('23-internetsiz'); need(True, 'without internet it says what to do'); tap('Bekor qilish'); sh('svc', 'wifi', 'enable'); sh('svc', 'data', 'enable')
    crash = adb('logcat', '-d', '-b', 'crash'); need(PKG not in crash, 'no crashes')
    print('ALL PASSED', len(passed), '| NOTES', notes)
finally:
    with open(OUT + '/log.txt', 'w') as f:
        f.write('\n'.join(passed) + '\n--- notes\n' + '\n'.join(notes) + '\n--- crash\n' + adb('logcat', '-d', '-b', 'crash')[-8000:])
        f.write('\n---\n' + '\n'.join(l for l in adb('logcat', '-d').splitlines() if re.search(r'burkozel|AndroidRuntime', l))[-20000:])
