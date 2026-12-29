#!/usr/bin/env python3
"""
Проверка «Отбоя» на эмуляторе Android (запускается в GitHub Actions).

Ставит APK, проходит по экранам как человек, делает скриншоты и проверяет,
что приложение не падает. Затем ставит тестовый будильник, блокирует экран
и смотрит, что будильник сработал (или ждёт отбоя, если сейчас тревога).

Режимы:
  smoke.py check  <apk> <папка> [<apk со старым номером>] — полная проверка новой версии (до выпуска);
      третий APK — та же сборка с номером 1: на ней проверяется окно «Вышла версия …» при входе
  smoke.py update <прошлая apk> <папка>  — проверка автообновления (после выпуска):
      ставится прошлая версия, в «Ещё» нажимается «Обновить», должна встать свежая из релиза.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "ua.otboi.app"
MODE, APK, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
OLD_APK = sys.argv[4] if len(sys.argv) > 4 else ""
os.makedirs(OUT, exist_ok=True)
LOG = open(os.path.join(OUT, "summary.txt"), "w", encoding="utf-8")
problems = []


def log(msg):
    line = time.strftime("%H:%M:%S ") + msg
    print(line, flush=True)
    LOG.write(line + "\n")
    LOG.flush()


def adb(*args, timeout=120):
    try:
        return subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        return subprocess.CompletedProcess(args, 1, "", "timeout")


def shell(cmd, timeout=60):
    return adb("shell", cmd, timeout=timeout)


def shot(name):
    path = os.path.join(OUT, name + ".png")
    data = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout
    with open(path, "wb") as f:
        f.write(data)
    log(f"скриншот {name}.png ({len(data)} байт)")


def screen_size():
    m = re.search(r"(\d+)x(\d+)", shell("wm size").stdout)
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 2400)


W, H = 1080, 2400


def dump():
    for _ in range(4):
        r = shell("uiautomator dump /sdcard/ui.xml", timeout=40)
        if "dumped" in (r.stdout + r.stderr):
            xml = adb("exec-out", "cat", "/sdcard/ui.xml").stdout
            try:
                return ET.fromstring(xml)
            except ET.ParseError:
                pass
        time.sleep(2)
    return None


def texts():
    root = dump()
    if root is None:
        return []
    return [n.get("text") for n in root.iter("node") if n.get("text")]


def find(text, exact=False):
    root = dump()
    if root is None:
        return None
    for n in root.iter("node"):
        t = n.get("text") or ""
        d = n.get("content-desc") or ""
        ok = (t == text or d == text) if exact else (text in t or text in d)
        if ok:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds", "")))
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def clear_dialogs():
    """Системные окна «… isn't responding» после загрузки эмулятора закрывают экран — убираем их."""
    for _ in range(6):
        t = texts()
        joined = " | ".join(t)
        # Системное окно ANR — отдельная строка «<приложение> isn't responding» (эмулятор на английском).
        anr = [x for x in t if x.strip().endswith("isn't responding")]
        if anr:
            if any(n in x for x in anr for n in ("bylarik", "Отбой", "Otboi")):
                problems.append("приложение зависло (ANR)")
                log("!!! приложение не отвечает: " + " | ".join(anr))
            p = find("Wait", exact=True) or find("Подождать", exact=True) or find("Close app", exact=True)
            if not p:
                return
            shell(f"input tap {p[0]} {p[1]}")
            log("закрыл системное окно: " + joined[:80])
            time.sleep(3)
        elif "keeps stopping" in joined or "has stopped" in joined:
            log("системное окно об ошибке: " + joined[:120])
            if any(n in joined for n in ("bylarik", "Отбой", "Otboi")):
                problems.append("приложение остановилось")
            p = find("Close app", exact=True) or find("OK", exact=True)
            if p:
                shell(f"input tap {p[0]} {p[1]}")
            time.sleep(2)
        else:
            return


def tap(text, exact=False, tries=3, wait=2.5):
    for _ in range(tries):
        clear_dialogs()
        p = find(text, exact)
        if p:
            shell(f"input tap {p[0]} {p[1]}")
            log(f"нажал «{text}»")
            time.sleep(wait)
            return True
        time.sleep(2)
    log(f"НЕ НАШЁЛ «{text}»")
    return False


def scroll_to(text, swipes=10):
    clear_dialogs()
    for _ in range(swipes):
        p = find(text)
        if p and p[1] < H * 0.85:
            return p
        shell(f"input swipe {W // 2} {int(H * 0.75)} {W // 2} {int(H * 0.35)} 350")
        time.sleep(1.5)
    return find(text)


def crash_text():
    lc = adb("logcat", "-d", "-b", "crash").stdout
    blocks = [b for b in lc.split("FATAL EXCEPTION") if PKG in b]
    return ("FATAL EXCEPTION" + blocks[0])[:4000] if blocks else ""


def alive():
    return shell(f"pidof {PKG}").stdout.strip() != ""


def check(step):
    c = crash_text()
    if c:
        problems.append(f"{step}: приложение упало")
        log(f"!!! ПАДЕНИЕ на шаге «{step}»:\n{c}")
        with open(os.path.join(OUT, "crash.txt"), "w", encoding="utf-8") as f:
            f.write(c)
        return False
    return True


def ringing():
    acts = shell("dumpsys activity activities", timeout=60).stdout
    return re.search(r"[Rr]esumed\w*[:=].*RingActivity", acts) is not None


def notif_text():
    out = shell("dumpsys notification --noredact", timeout=60).stdout
    keep = []
    for block in out.split("NotificationRecord")[1:]:
        if f"pkg={PKG}" in block:
            for k in ("android.title", "android.text"):
                m = re.search(k + r"=String \((.*?)\)", block)
                if m:
                    keep.append(m.group(1))
    return " | ".join(keep)



def version():
    m = re.search(r"versionName=(\S+)", shell(f"dumpsys package {PKG}").stdout)
    return m.group(1) if m else ""


def set_lang(tag):
    """Язык приложения (как «Язык приложения» в настройках Android 13+)."""
    shell(f"cmd locale set-app-locales {PKG} --locales {tag}")
    shell(f"am force-stop {PKG}")
    time.sleep(1)
    shell(f"am start -W -n {PKG}/.ui.MainActivity")
    time.sleep(6)
    clear_dialogs()
    log(f"язык приложения: {tag}")


def open_tab(name):
    if tap(name, exact=True, wait=3, tries=2):
        return True
    # Приложение не на экране (например, после звонка) — открываем и пробуем ещё раз.
    shell("input keyevent KEYCODE_WAKEUP")
    shell("wm dismiss-keyguard")
    shell(f"am start -W -n {PKG}/.ui.MainActivity")
    time.sleep(4)
    return tap(name, exact=True, wait=3)


def more_menu(tab="Ещё", back="Назад"):
    """Вкладка «Ещё», главное меню (если открыт раздел — назад)."""
    open_tab(tab)
    for _ in range(2):
        b = find(back, exact=True)
        if not b:
            break
        shell(f"input tap {b[0]} {b[1]}")
        time.sleep(1.5)


def hide_ime():
    """Спрятать клавиатуру, только если она открыта (иначе «назад» закроет окно)."""
    if "mInputShown=true" in shell("dumpsys input_method", timeout=30).stdout:
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)


def find_all(text, exact=True):
    root = dump()
    out = []
    if root is None:
        return out
    for n in root.iter("node"):
        t = n.get("text") or ""
        d = n.get("content-desc") or ""
        if (t == text or d == text) if exact else (text in t or text in d):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds", "")))
            out.append(((x1 + x2) // 2, (y1 + y2) // 2))
    return out


def open_more(tab, item, back="Назад"):
    """«Ещё» → раздел. Если открыт другой раздел — сначала назад в меню."""
    more_menu(tab, back)
    p = scroll_to(item)
    if not p:
        problems.append(f"в «{tab}» нет раздела «{item}»")
        return False
    shell(f"input tap {p[0]} {p[1]}")
    log(f"открыл раздел «{item}»")
    time.sleep(2)
    return True


def settle():
    shell("settings put system screen_off_timeout 600000")
    log("жду, пока система успокоится после загрузки")
    time.sleep(40)
    shell("input keyevent KEYCODE_WAKEUP")
    shell("wm dismiss-keyguard")
    shell("input keyevent KEYCODE_HOME")
    time.sleep(5)
    clear_dialogs()


def prepare():
    global W, H
    adb("wait-for-device")
    W, H = screen_size()
    log(f"экран {W}x{H}")
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    shell("setprop persist.sys.timezone Europe/Kiev")
    shell("service call alarm 3 s16 Europe/Kiev")
    log("время на эмуляторе: " + shell("date").stdout.strip())
    settle()


def grant():
    shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    shell(f"cmd deviceidle whitelist +{PKG}")
    shell(f"appops set {PKG} USE_FULL_SCREEN_INTENT allow")
    shell(f"appops set {PKG} REQUEST_INSTALL_PACKAGES allow")


VOICE_CHECK = False


def voice_log():
    out = adb("logcat", "-d", "-s", "bylarik-voice", timeout=60).stdout
    lines = [l.split("bylarik-voice", 1)[-1].strip(" :") for l in out.splitlines() if "bylarik-voice" in l]
    return " | ".join(lines[-3:])


def stop_ringing(dismiss_label):
    """Выключить звонок: кнопкой или, если стоит «Как на iPhone», провести по полоске."""
    global VOICE_CHECK
    if VOICE_CHECK:
        # Голос начинает через 4 секунды после звонка — ждём, что он сказал.
        VOICE_CHECK = False
        for _ in range(12):
            t = voice_log()
            if any(k in t for k in ("spoke", "no voice", "failed", "error")):
                break
            time.sleep(2)
        shot("10a_ru_zvonit_golos")
        log("голос при звонке: " + (voice_log() or "в журнале ничего"))
    s = find("Проведи, чтобы выключить", exact=True) or find("Slide to stop", exact=True)
    if s:
        y = s[1]
        shell(f"input swipe 150 {y} {W - 60} {y} 700")
        log("провёл по полоске «Проведи, чтобы выключить»")
        time.sleep(3)
        if ringing():
            problems.append("свайп по полоске не выключил будильник")
        return
    tap(dismiss_label, exact=True, wait=3)


def test_alarm(button, wake_label, dismiss_label, prefix, main_tab, not_today, snooze_label=None):
    """Тестовый будильник при выключенном экране: звонит, или ждёт отбоя (если сейчас тревога)."""
    p = scroll_to(button)
    if not p:
        problems.append(f"нет кнопки «{button}»")
        return
    shell(f"input tap {p[0]} {p[1]}")
    log("поставил тестовый будильник")
    time.sleep(2)
    shell("input keyevent KEYCODE_HOME")
    time.sleep(1)
    shell("input keyevent KEYCODE_SLEEP")
    rang = False
    for _ in range(26):
        time.sleep(5)
        if ringing():
            rang = True
            break
    time.sleep(3)
    log("уведомление: " + notif_text())
    if rang:
        log("БУДИЛЬНИК ЗВОНИТ поверх блокировки")
        shot(f"{prefix}_zvonit")
        if snooze_label and tap(snooze_label, exact=True, wait=3):
            log(f"нажал «{snooze_label}»")
            return
        stop_ringing(dismiss_label)
        return
    n = notif_text()
    shell("input keyevent KEYCODE_WAKEUP")
    shell("wm dismiss-keyguard")
    time.sleep(2)
    shell(f"am start -n {PKG}/.ui.MainActivity")
    time.sleep(5)
    open_tab(main_tab)
    if "отбо" in n.lower() or "all-clear" in n.lower() or "відбо" in n.lower():
        log("сейчас тревога — будильник правильно ждёт отбоя")
        shot(f"{prefix}_zhdyot_otboya")
        p2 = scroll_to(wake_label)
        if p2:
            shell(f"input tap {p2[0]} {p2[1]}")
        for _ in range(6):
            time.sleep(2)
            if ringing():
                break
        if ringing():
            shot(f"{prefix}_zvonit")
            if snooze_label and tap(snooze_label, exact=True, wait=3):
                log(f"нажал «{snooze_label}»")
                return
            stop_ringing(dismiss_label)
        else:
            problems.append("кнопка «разбудить сейчас» не включила звонок")
            # Снимаем ожидание, чтобы не мешало дальше.
            p3 = scroll_to(not_today)
            if p3:
                shell(f"input tap {p3[0]} {p3[1]}")
                time.sleep(2)
    else:
        problems.append("тестовый будильник не сработал")


def share(url):
    """«Поделиться» → bylarik, как это делают Spotify и YouTube Music."""
    shell(f"am start -W -a android.intent.action.SEND -t text/plain -n {PKG}/.ui.ShareActivity "
          f"--es android.intent.extra.TEXT '{url}'")


def music_picker_test():
    """Вкладки Spotify и YouTube Music: вставить ссылку, «Поделиться», поиск.
    Spotify на эмуляторе нет — должно быть предупреждение, что утром зазвонит обычная мелодия."""
    if not tap("Spotify", exact=True, wait=2):
        problems.append("музыка: нет вкладки «Spotify»")
        return
    shot("04d_ru_spotify_vkladka")
    if not find("Spotify не установлен"):
        problems.append("музыка: нет предупреждения, что Spotify не установлен")
    p = scroll_to("Вставить ссылку")
    if not p:
        problems.append("музыка: нет кнопки «Вставить ссылку»")
        return
    shell(f"input tap {p[0]} {p[1]}")
    time.sleep(2)
    if not tap("Ссылка на песню или плейлист", exact=True, wait=1):
        problems.append("музыка: нет поля для ссылки")
        shell("input keyevent KEYCODE_BACK")
        return
    shell("input text 'https://music.youtube.com/watch?v=dQw4w9WgXcQ'")
    time.sleep(2)
    hide_ime()
    if not find("Это ссылка YouTube Music", exact=False):
        problems.append("музыка: ссылку YouTube Music в окне Spotify не заметил")
    # Стираем и вставляем ссылку Spotify.
    tap("Ссылка на песню или плейлист", exact=True, wait=1)
    shell("input keyevent KEYCODE_MOVE_END")
    shell("input keyevent " + " ".join(["KEYCODE_DEL"] * 60))
    shell("input text 'https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC'")
    time.sleep(7)
    hide_ime()
    shot("04e_ru_spotify_ssylka")
    if not find("Песня", exact=True):
        problems.append("музыка: ссылка Spotify не распознана")
    if tap("Поставить", exact=True, wait=6):
        for _ in range(4):
            if find("ТЕКУЩИЙ ВЫБОР", exact=True):
                break
            shell(f"input swipe {W // 2} {int(H * 0.35)} {W // 2} {int(H * 0.75)} 350")
            time.sleep(1.5)
        shot("04f_ru_spotify_vybran")
        log("после «Поставить»: " + " / ".join(texts()[:20]))
        if not find("ТЕКУЩИЙ ВЫБОР", exact=True):
            problems.append("музыка: нет «Текущего выбора»")
    else:
        problems.append("музыка: нет кнопки «Поставить»")

    # «Поделиться» при открытом окне: сразу выбирается, вкладка — YouTube Music.
    share("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=test")
    time.sleep(8)
    shot("04g_ru_podelilsya")
    now = texts()
    log("после «Поделиться»: " + " / ".join(now[:20]))
    if not (find("ТЕКУЩИЙ ВЫБОР", exact=True) and find("Rick Astley")):
        problems.append("музыка: «Поделиться» не выбрало песню в открытом окне")

    # Меню песни и поиск.
    if tap("Действия", exact=True, wait=2):
        shot("04h_ru_menyu_pesni")
        if not find("Убрать из списка", exact=True):
            problems.append("музыка: в меню песни нет «Убрать из списка»")
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)
    else:
        problems.append("музыка: у песни нет меню")
    if tap("Поиск музыки", exact=True, wait=2):
        shot("04i_ru_poisk")
        if not find("Поиск в YouTube Music", exact=True):
            problems.append("музыка: не открылся поиск")
        tap("Отмена", exact=True, wait=1.5)
    else:
        problems.append("музыка: нет кнопки поиска")
    check("музыка из Spotify и YouTube Music")


def share_sheet_test():
    """«Поделиться», когда окно выбора закрыто: спрашиваем, на какой будильник поставить."""
    share("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC?si=test")
    time.sleep(7)
    shot("04j_ru_okno_podelitsya")
    log("окно «Поделиться»: " + " / ".join(texts()[:20]))
    if not find("ПОСТАВИТЬ НА БУДИЛЬНИК", exact=True):
        problems.append("«Поделиться»: нет окна выбора будильника")
        return
    if tap("Gym · ", wait=2):
        shot("04k_ru_postavil")
        if not any("Never Gonna Give You Up" in t or "Spotify" in t for t in texts() if "·" in t):
            problems.append("«Поделиться»: музыка не поставилась на будильник")
        # Второе нажатие возвращает прежний звук.
        tap("Gym · ", wait=2)
        if not find("Маримба"):
            problems.append("«Поделиться»: второе нажатие не вернуло прежнюю мелодию")
    else:
        problems.append("«Поделиться»: в окне нет будильника")
    tap("Готово", exact=True, wait=2)
    # Чужой текст: окна быть не должно.
    share("просто текст")
    time.sleep(3)
    if find("ПОСТАВИТЬ НА БУДИЛЬНИК", exact=True):
        problems.append("«Поделиться»: обычный текст принят за музыку")
    check("«Поделиться»")
    shell(f"am start -W -n {PKG}/.ui.MainActivity")
    time.sleep(3)


def snooze_test():
    """Отложили тестовый будильник: на главном «SNOOZED», в уведомлении — до скольки, в виджете — «snoozed»;
    «Cancel snooze» всё убирает."""
    shell("input keyevent KEYCODE_WAKEUP")
    shell("wm dismiss-keyguard")
    time.sleep(2)
    n = notif_text()
    log("отложен, уведомление: " + n)
    if "snoozed until" not in n.lower():
        problems.append("отложенный: нет уведомления «Alarm snoozed until …»")
    shell("input keyevent KEYCODE_HOME")
    time.sleep(3)
    # Виджет мог оказаться на другой странице главного экрана — листаем.
    home = " / ".join(texts()[:30])
    for swipe in ((int(W * 0.85), int(W * 0.15)), (int(W * 0.85), int(W * 0.15)), (int(W * 0.15), int(W * 0.85)),
                  (int(W * 0.15), int(W * 0.85)), (int(W * 0.15), int(W * 0.85))):
        if "snoozed" in home or "No alert" in home or "Next wake-up" in home.title():
            break
        shell(f"input swipe {swipe[0]} {int(H * 0.45)} {swipe[1]} {int(H * 0.45)} 300")
        time.sleep(2)
        home = " / ".join(texts()[:30])
    shot("19w_en_vidzhet_otlozhen")
    log("виджет: " + home)
    if "snoozed" not in home:
        if "No alert" in home or "Alert" in home:
            problems.append("отложенный: виджет не показывает «snoozed»")
        else:
            log("виджета на главном экране не нашёл — его проверку пропускаю")
    shell(f"am start -W -n {PKG}/.ui.MainActivity")
    time.sleep(3)
    open_tab("Alarms")
    if wait_for("SNOOZED", 6):
        shot("19s_en_otlozhen")
        log("главный экран: " + " / ".join(texts()[:12]))
        p = scroll_to("Cancel snooze")
        if p:
            shell(f"input tap {p[0]} {p[1]}")
            time.sleep(2)
            if find("SNOOZED", exact=True):
                problems.append("отложенный: «Cancel snooze» не убрал карточку")
            if "snoozed until" in notif_text().lower():
                problems.append("отложенный: уведомление осталось после «Cancel snooze»")
            shot("19t_en_otlozhen_vyklyuchen")
        else:
            problems.append("отложенный: нет кнопки «Cancel snooze»")
    else:
        problems.append("отложенный: на главном нет карточки «SNOOZED»")
        log("на главном: " + " / ".join(texts()[:20]))
    check("отложенный будильник")


def world_test():
    """Часы → Мир: город из подсказок, город через поиск, удаление."""
    if not tap("Мир", exact=True, wait=2):
        problems.append("нет переключателя «Мир»")
        return
    shot("11w_ru_mir_pusto")
    if not tap("Лондон", wait=2):
        problems.append("мир: нет подсказки «Лондон»")
    if tap("+ Добавить город", exact=True, wait=2):
        if tap("Поиск города", exact=True, wait=1):
            shell("input text Tok")
            time.sleep(2)
            shot("11w_ru_mir_poisk")
            hide_ime()
            if not tap("Токио", exact=True, wait=2):
                problems.append("мир: поиск «Tok» не нашёл «Токио»")
                shell("input keyevent KEYCODE_BACK")
                time.sleep(1)
        else:
            problems.append("мир: нет поля поиска")
    else:
        problems.append("мир: нет кнопки «+ Добавить город»")
    shot("11w_ru_mir")
    log("мировые часы: " + " / ".join(texts()[:20]))
    if not (find("Токио", exact=True) and find("Лондон", exact=True)):
        problems.append("мир: в списке нет Лондона и Токио")
    if tap("Изменить", exact=True, wait=1.5):
        shot("11w_ru_mir_izmenit")
        bins = find_all("Удалить")
        if bins:
            shell(f"input tap {bins[0][0]} {bins[0][1]}")
            time.sleep(1.5)
            if find("Лондон", exact=True):
                problems.append("мир: удаление города не сработало")
        tap("Готово", exact=True, wait=1)
    else:
        problems.append("мир: нет кнопки «Изменить»")
    check("мировые часы")


def screen_state():
    """Для журнала: экран включён ли, показана ли блокировка."""
    p = shell("dumpsys power", timeout=30).stdout
    w = re.search(r"mWakefulness=(\w+)", p)
    a = shell("dumpsys activity activities", timeout=60).stdout
    k = re.search(r"mKeyguardShowing=(\w+)", a) or re.search(r"keyguardShowing=(\w+)", a)
    o = re.search(r"mAodShowing=(\w+)", a)
    return f"экран {w.group(1) if w else '?'}, блокировка {k.group(1) if k else '?'}, aod {o.group(1) if o else '?'}"


def app_logcat(n=25):
    out = adb("logcat", "-d", timeout=60).stdout
    keys = ("RingActivity", "BAL_", "FullScreen", "fullScreen", "FSI", "WakeCheck", "ua.otboi.app")
    lines = [l[:700] for l in out.splitlines() if any(k in l for k in keys)]
    return "\n".join(lines[-n:])


def alarm_on():
    """Служба будильника ещё работает, то есть он звонит (или ждёт отбоя)."""
    return "WakeService" in shell(f"dumpsys activity services {PKG}", timeout=60).stdout


def notif_ids():
    out = shell("dumpsys notification --noredact", timeout=60).stdout
    return sorted(set(re.findall(rf"NotificationRecord\(\S+ pkg={re.escape(PKG)} \S+ id=(\d+)", out)))


def service(action, extra=""):
    """Команда службе будильника напрямую (на эмуляторе есть root)."""
    return shell(f"am start-foreground-service -n {PKG}/.alarm.WakeService -a ua.otboi.app.action.{action} {extra}").stdout


def awake():
    return "mWakefulness=Awake" in shell("dumpsys power", timeout=30).stdout


def wait_ringing(sec):
    for _ in range(max(1, sec // 2)):
        if ringing():
            return True
        time.sleep(2)
    return ringing()


def unlock(pin):
    shell("input keyevent KEYCODE_WAKEUP")
    time.sleep(1)
    shell("wm dismiss-keyguard")
    time.sleep(2)
    shell(f"input text {pin}")
    shell("input keyevent KEYCODE_ENTER")
    time.sleep(3)


def ring_scenarios(tag, bad):
    """Будильник звонит, а экран звонка закрыли: его всегда можно вернуть и выключить.
    bad(текст) — куда писать найденные беды (у старой версии — просто в журнал)."""
    def ring(where):
        service("DISMISS")
        time.sleep(1)
        out = service("RING", f"--es label 'Проба' --es reason '{where}' --el alarmId -1")
        time.sleep(3)
        if not alarm_on():
            bad(f"{where}: будильник не зазвонил ({out.strip()[:120]})")

    def log_state(what):
        log(f"[{tag}] {what}: экран звонка {'есть' if ringing() else 'НЕТ'}, звонит {alarm_on()}, "
            f"уведомления {notif_ids()}, {screen_state()}")

    adb("logcat", "-c")
    # 1. Телефон разблокирован, приложение открыто.
    shell("input keyevent KEYCODE_WAKEUP")
    shell("wm dismiss-keyguard")
    shell(f"am start -W -n {PKG}/.ui.MainActivity")
    time.sleep(3)
    ring("в приложении")
    if not wait_ringing(8):
        bad("приложение открыто: экран звонка не появился")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(4)
    log_state("«Назад»")
    if not ringing():
        bad("«Назад» спрятал звонящий будильник")
    shell("input keyevent KEYCODE_HOME")
    time.sleep(4)
    log_state("«Домой»")
    shot(f"10h_{tag}_1_domoi")
    shell(f"am start -n {PKG}/.ui.MainActivity")
    back = wait_ringing(8)
    log_state("снова вошёл в приложение")
    shot(f"10h_{tag}_2_vhod")
    if not back:
        bad("вход в приложение не показал, что будильник звонит")

    # 2. «Домой», потом кнопка питания: телефон без блокировки.
    shell("input keyevent KEYCODE_HOME")
    time.sleep(6)
    shell("input keyevent KEYCODE_SLEEP")
    time.sleep(6)
    log_state("«Домой» и выключил экран")
    if not awake():
        shell("input keyevent KEYCODE_WAKEUP")
        time.sleep(5)
    log_state("включил экран")
    shot(f"10h_{tag}_3_pitanie")
    if not ringing():
        # Экран звонка или уведомление с кнопками поверх всего — выключить можно в обоих случаях.
        if not ({"42", "43"} & set(notif_ids())):
            bad("после кнопки питания нет ни экрана звонка, ни уведомления")

    # 3. Уведомление: смахнули — возвращается; «Выключить» работает.
    shell("input keyevent KEYCODE_WAKEUP")
    shell("wm dismiss-keyguard")
    time.sleep(1)
    shell("input keyevent KEYCODE_HOME")
    time.sleep(3)
    for speed in (350, 120):
        shell("cmd statusbar expand-notifications")
        time.sleep(3)
        t = find("Будильник Проба")
        if not t:
            log(f"[{tag}] в шторке нет уведомления: " + " / ".join(texts()[:15]))
            break
        before = notif_ids()
        shell(f"input swipe {int(W * 0.15)} {t[1]} {int(W * 0.97)} {t[1]} {speed}")
        time.sleep(4)
        log(f"[{tag}] смахнул уведомление: было {before}, стало {notif_ids()}")
        shot(f"10h_{tag}_4_smahnul")
        if alarm_on() and not ({"42", "43"} & set(notif_ids())):
            bad("смахнули уведомление — звонит, а выключить нечем")
            break
    shell("cmd statusbar expand-notifications")
    time.sleep(3)
    if tap("Выключить", exact=True, wait=4) and alarm_on():
        bad("«Выключить» в уведомлении не сработало")
    log_state("«Выключить» в уведомлении")
    shell("cmd statusbar collapse")

    # 4. Телефон с PIN-кодом, как у людей.
    shell("locksettings set-pin 1234")
    time.sleep(2)
    shell("input keyevent KEYCODE_SLEEP")
    time.sleep(4)
    ring("заблокирован")
    if not wait_ringing(10):
        bad("заблокирован: экран звонка не появился")
    log_state("PIN, звонок")
    shell("input keyevent KEYCODE_SLEEP")
    time.sleep(5)
    log_state("PIN, выключил экран")
    shell("input keyevent KEYCODE_WAKEUP")
    back = wait_ringing(8)
    log_state("PIN, включил экран")
    shot(f"10h_{tag}_5_pin_pitanie")
    if not back:
        bad("заблокирован: выключили и включили экран — экрана звонка нет")
    shell("input keyevent KEYCODE_HOME")
    time.sleep(7)
    log_state("PIN, «Домой»")
    shot(f"10h_{tag}_6_pin_domoi")
    if not ringing():
        bad("заблокирован: «Домой» спрятал экран звонка")
    # Пользовались телефоном, зазвонил, нажали питание.
    service("DISMISS")
    time.sleep(2)
    unlock("1234")
    shell("input keyevent KEYCODE_HOME")
    time.sleep(8)
    ring("пользуются телефоном")
    log_state("PIN, пользуются телефоном")
    shot(f"10h_{tag}_7_pin_v_ispolzovanii")
    shell("input keyevent KEYCODE_SLEEP")
    time.sleep(6)
    log_state("PIN, нажал питание")
    if not awake():
        shell("input keyevent KEYCODE_WAKEUP")
    back = wait_ringing(8)
    log_state("PIN, экран включён")
    shot(f"10h_{tag}_8_pin_pitanie")
    if not back:
        bad("пользовались телефоном, выключили экран — экран звонка не появился")
        log("журнал системы:\n" + app_logcat(40))
    # Выключаем с экрана звонка, поверх блокировки.
    if back:
        stop_ringing("Выключить")
        time.sleep(3)
        if alarm_on():
            bad("поверх блокировки будильник не выключился")
    service("DISMISS")
    unlock("1234")
    shell("locksettings clear --old 1234")
    time.sleep(1)
    shell("input keyevent KEYCODE_WAKEUP")
    shell("wm dismiss-keyguard")
    # После выключения приложение открывается как обычно, без экрана звонка.
    shell(f"am start -W -n {PKG}/.ui.MainActivity")
    time.sleep(4)
    log_state("после выключения")
    if ringing():
        bad("экран звонка открывается, хотя будильник выключен")
    check("закрытый экран звонка")


def lost_screen_test():
    ring_scenarios("ru", lambda t: problems.append("закрытый экран звонка: " + t))


def ring_mode():
    """Быстрая проверка одного звонка (на ветке dev, когда в сообщении коммита есть [ring]):
    сначала прошлая версия из релизов — только в журнал, потом новая."""
    old = "/tmp/release.apk"
    subprocess.run(["curl", "-sSL", "-o", old, "https://github.com/1larik1/bylarik/releases/latest/download/bylarik.apk"], timeout=180)
    for tag, apk, bad in (
        ("old", old, lambda t: log("СТАРАЯ ВЕРСИЯ: " + t)),
        ("new", APK, lambda t: problems.append("закрытый экран звонка: " + t)),
    ):
        # У сборок с dev своя подпись, поверх релиза они не ставятся.
        adb("uninstall", PKG)
        r = adb("install", "-r", apk, timeout=300)
        if "Success" not in r.stdout and tag == "new":
            problems.append("APK не установился")
            return
        log(f"установка {tag}: " + (r.stdout + r.stderr).strip().splitlines()[-1] + ", версия " + version())
        grant()
        set_lang("ru-RU")
        ring_scenarios(tag, bad)


def sound_mode():
    """Быстрая проверка окна «Сигнал будильника» (на dev с «[sound]» в сообщении коммита)."""
    r = adb("install", "-r", APK, timeout=300)
    log("установка: " + (r.stdout + r.stderr).strip().splitlines()[-1] + ", версия " + version())
    grant()
    set_lang("ru-RU")
    open_tab("Будильники")
    if tap("Пн–Пт", wait=3):
        p = scroll_to("Работа, пары")
        if p:
            shell(f"input tap {p[0]} {p[1]}")
            time.sleep(1)
            shell("input text Gym")
            time.sleep(1)
            hide_ime()
        scroll_to("Плавно нарастает")
        tap("Мелодия телефона", exact=True, wait=3)
        shot("04a_ru_melodii")
        tap("Маримба", exact=True, wait=3)
        shot("04b_ru_marimba")
        music_picker_test()
        tap("Мелодии", exact=True, wait=2)
        tap("Маримба", exact=True, wait=2)
        tap("Spotify", exact=True, wait=2)
        shot("04l_ru_spisok")
        tap("Мелодии", exact=True, wait=1)
        tap("Назад", exact=True, wait=2)
        shot("04m_ru_redaktor")
        p = scroll_to("Сохранить")
        if p:
            shell(f"input tap {p[0]} {p[1]}")
            time.sleep(3)
        share_sheet_test()
    else:
        problems.append("не открылся редактор будильника")
    # Таймер: то же окно, но только мелодии.
    open_tab("Часы")
    if tap("Мелодия таймера", exact=True, wait=3):
        shot("04n_ru_taimer")
        if find("Spotify", exact=True):
            problems.append("у таймера не должно быть вкладки Spotify")
        tap("Назад", exact=True, wait=2)
    else:
        problems.append("таймер: не открылся выбор мелодии")
    check("окно выбора звука")


def wait_check(seconds):
    """Ждём вопрос «Ты встал?»: (показан экран, есть уведомление)."""
    notif = False
    for _ in range(max(1, seconds // 3)):
        if "Ты встал?" in notif_text():
            notif = True
            if wait_for("Ты встал?", 6):
                return True, True
        time.sleep(2)
    return False, notif


def wake_check_test():
    """После выключения тестового будильника телефон снова «засыпает». Через минуту — «Ты встал?»;
    молчим — будильник звонит снова; второй раз отвечаем «Я встал»."""
    log("контроль подъёма: " + screen_state())
    shell("input keyevent KEYCODE_SLEEP")
    adb("logcat", "-c")
    log("контроль подъёма: экран выключен, жду «Ты встал?»")
    shown, notif = wait_check(110)
    if not shown:
        if notif:
            problems.append("контроль подъёма: уведомление есть, а экрана «Ты встал?» нет")
            shot("10k_ru_tolko_uvedomlenie")
        else:
            problems.append("контроль подъёма: не спросил «Ты встал?»")
        log("состояние: " + screen_state())
        log("журнал системы:\n" + app_logcat())
    else:
        shot("10k_ru_ty_vstal")
        log("спросил: " + " / ".join(texts()[:8]) + "; " + screen_state())
        # Не отвечаем — через 30 секунд будильник должен зазвонить снова.
        again = None
        for _ in range(25):
            time.sleep(2)
            if not find("Ты встал?", exact=True):
                again = find("Проведи, чтобы выключить", exact=True) or find("Выключить", exact=True)
                if again:
                    break
        if again:
            shot("10k_ru_snova_zvonit")
            log("контроль подъёма: нет ответа — звонит снова. " + notif_text())
            stop_ringing("Выключить")
            # Второй раз отвечаем «Я встал».
            shell("input keyevent KEYCODE_SLEEP")
            shown2, _ = wait_check(110)
            if shown2:
                shot("10k_ru_ty_vstal_2")
                tap("Я встал", exact=True, wait=3)
                if find("Ты встал?", exact=True):
                    problems.append("контроль подъёма: «Я встал» не сработал")
                else:
                    log("контроль подъёма: «Я встал» — больше не звонит")
            else:
                problems.append("контроль подъёма: второй раз не спросил")
        else:
            problems.append("контроль подъёма: без ответа будильник не зазвонил снова")
            log("на экране: " + " / ".join(texts()[:10]))
            log("журнал системы:\n" + app_logcat())
    check("контроль подъёма (звонок)")
    # Если что-то осталось звонить — выключаем, чтобы не мешало дальше.
    shell("input keyevent KEYCODE_WAKEUP")
    time.sleep(2)
    for _ in range(2):
        if not ringing() or find("Ты встал?", exact=True):
            break
        stop_ringing("Выключить")
    if find("Ты встал?", exact=True):
        tap("Я встал", exact=True, wait=2)
    shell("wm dismiss-keyguard")
    shell(f"am start -W -n {PKG}/.ui.MainActivity")
    time.sleep(3)
    # Выключаем контроль, чтобы не мешал дальше.
    if open_more("Ещё", "Контроль подъёма"):
        tap("Спрашивать «Ты встал?»", exact=True, wait=2)


def wait_for(text, seconds=20, exact=True):
    for _ in range(max(1, seconds // 2)):
        p = find(text, exact)
        if p:
            return p
        time.sleep(2)
    return None


def prompt_test():
    """Окно «Вышла версия …» при входе. Копия с номером сборки 1 видит в релизах версию новее."""
    r = adb("install", "-r", OLD_APK, timeout=300)
    if "Success" not in r.stdout:
        problems.append("копия для проверки обновления не встала")
        return
    grant()
    adb("logcat", "-b", "crash", "-c")
    set_lang("ru-RU")
    p = wait_for("Позже", 45)
    shot("00a_ru_okno_obnovleniya")
    if not p:
        problems.append("при входе не появилось окно обновления")
        log("на экране: " + " / ".join(texts()[:20]))
        return
    log("окно обновления: " + " / ".join(texts()[:12]))
    shell(f"input tap {p[0]} {p[1]}")
    time.sleep(2)
    if find("Позже", exact=True):
        problems.append("«Позже» не закрыло окно обновления")
    # Снова зашли — после «Позже» окно не пристаёт, а обновление ждёт в «Ещё».
    shell(f"am force-stop {PKG}")
    shell(f"am start -W -n {PKG}/.ui.MainActivity")
    time.sleep(10)
    if find("Позже", exact=True):
        problems.append("окно обновления вернулось сразу после «Позже»")
    if open_tab("Ещё") and scroll_to("Вышла версия"):
        shot("00b_ru_obnovlenie_v_eshche")
    else:
        problems.append("после «Позже» обновления нет в «Ещё»")
    # «Обновить» в окне: скачивает и открывает системный установщик.
    shell(f"pm clear {PKG}")
    grant()
    set_lang("ru-RU")
    if wait_for("Позже", 24) and tap("Обновить", exact=True, wait=3):
        ok = None
        for _ in range(25):
            ok = find("Update", exact=True) or find("Install", exact=True) or find("update this app")
            if ok:
                break
            time.sleep(2)
        shot("00c_ustanovshchik")
        log("после «Обновить»: " + " / ".join(texts()[:12]))
        if not ok:
            problems.append("окно обновления: не открылся установщик")
        tap("Cancel", exact=True, wait=2) or shell("input keyevent KEYCODE_BACK")
    else:
        problems.append("окно обновления не появилось второй раз")
    check("окно обновления")
    adb("uninstall", PKG)
    log("копию для проверки обновления удалил")


def widget_test():
    """Кнопка «Добавить на главный экран» → окно launcher → виджет на главном экране."""
    open_more("Ещё", "Виджет")
    shot("06_ru_vidzhet_razdel")
    p = scroll_to("Добавить на главный экран")
    if not p:
        shot("06a_vidzhet_net_knopki")
        problems.append("нет кнопки «Добавить на главный экран»")
        return
    shell(f"input tap {p[0]} {p[1]}")
    time.sleep(4)
    shot("06a_vidzhet_zapros")
    log("окно добавления виджета: " + " / ".join(texts()[:15]))
    for label in ("Add to home screen", "ADD TO HOME SCREEN", "Add automatically", "ADD AUTOMATICALLY", "Add", "ADD"):
        q = find(label, exact=True)
        if q:
            shell(f"input tap {q[0]} {q[1]}")
            log(f"нажал «{label}»")
            time.sleep(4)
            break
    else:
        log("НЕ НАШЁЛ кнопку добавления виджета")
    bound = "ua.otboi.app.widget.ClockWidget" in shell("dumpsys appwidget", timeout=60).stdout
    log("виджет добавлен в систему: " + ("да" if bound else "нет"))
    if not bound:
        problems.append("виджет не добавился")
    shell("input keyevent KEYCODE_HOME")
    time.sleep(5)
    shot("06b_vidzhet_na_glavnom")
    log("на главном экране телефона: " + " / ".join(texts()[:30]))
    shell(f"am start -W -n {PKG}/.ui.MainActivity")
    time.sleep(4)
    open_more("Ещё", "Виджет")
    if scroll_to("Виджет уже на главном экране"):
        shot("06c_vidzhet_v_eshche")
    elif bound:
        problems.append("«Ещё» не видит добавленный виджет")
    # Другие виды виджета: выбираем, смотрим на главном экране телефона.
    for name, file in (("Круглый", "06d_vidzhet_kruglyi"), ("Крупный", "06e_vidzhet_krupnyi"),
                       ("Строка", "06f_vidzhet_stroka"), ("Подъём", "06g_vidzhet_podyom")):
        p = scroll_to(name)
        if not p:
            problems.append(f"нет вида виджета «{name}»")
            continue
        shell(f"input tap {p[0]} {p[1]}")
        time.sleep(2)
        shot(file + "_vybor")
        shell("input keyevent KEYCODE_HOME")
        time.sleep(4)
        shot(file)
        log(f"виджет «{name}»: " + " / ".join(texts()[:20]))
        shell(f"am start -W -n {PKG}/.ui.MainActivity")
        time.sleep(3)
        open_more("Ещё", "Виджет")
    p = scroll_to("Классика")
    if p:
        shell(f"input tap {p[0]} {p[1]}")
        time.sleep(2)
    else:
        problems.append("нет вида виджета «Классика»")
    check("виджет")


def check_mode():
    if OLD_APK:
        prompt_test()
    r = adb("install", "-r", APK, timeout=300)
    log("установка: " + (r.stdout + r.stderr).strip().splitlines()[-1])
    if "Success" not in r.stdout:
        problems.append("APK не установился")
        return
    log("версия: " + version())
    grant()
    adb("logcat", "-c")
    adb("logcat", "-b", "crash", "-c")

    # 1. Русский: первый запуск, выбор места, главный экран.
    set_lang("ru-RU")
    shot("01_ru_pervyi_zapusk")
    if not check("первый запуск") or not alive():
        problems.append("после запуска процесса нет")
        return
    tap("Вінницька обл.", wait=6)
    tap("Вінницький р-н", wait=3)
    tap("Весь район", wait=6)
    check("выбор места")
    # Включаем будильник 07:30, чтобы на главном экране был следующий подъём.
    p = find("Будильник 07:30", exact=True)
    if p:
        shell(f"input tap {p[0]} {p[1]}")
        time.sleep(3)
    else:
        log("НЕ НАШЁЛ переключатель будильника 07:30")
    time.sleep(6)  # погода
    shot("02_ru_glavnyi")
    log("на главном экране: " + " / ".join(texts()[:30]))
    if not any("ПОГОДА" in t for t in texts()):
        problems.append("нет карточки погоды")
    widget_test()
    open_tab("Будильники")

    # 2. Редактор: время (отдельное окно, ввод с клавиатуры), мелодии, описание, напоминание.
    if tap("Пн–Пт", wait=3):
        shot("03_ru_redaktor")
        if tap("нажми, чтобы изменить", exact=True, wait=2):
            shot("03a_ru_vremya_kolesiki")
            if tap("Ввести", exact=True, wait=2):
                # По одной цифре, как человек; после каждой — что в полях.
                for ch in "0645":
                    shell(f"input text {ch}")
                    time.sleep(0.8)
                    log(f"ввёл {ch}: " + " / ".join(texts()[:8]))
                shot("03b_ru_vremya_vvod")
                hide_ime()
                tap("Готово", exact=True, wait=2)
                if find("06:45", exact=True):
                    log("время введено с клавиатуры: 06:45")
                else:
                    problems.append("ввод времени с клавиатуры не сработал")
                    log("в редакторе: " + " / ".join(texts()[:15]))
            else:
                problems.append("в окне времени нет «Ввести»")
        else:
            problems.append("не открылось окно выбора времени")
        p = scroll_to("Например: работа, пары")
        if p:
            shell(f"input tap {p[0]} {p[1]}")
            time.sleep(1)
            shell("input text Gym")
            time.sleep(1)
            hide_ime()
        p = scroll_to("Что напомнить, когда зазвонит")
        if p:
            shell(f"input tap {p[0]} {p[1]}")
            time.sleep(1)
            shell("input text Take%sthe%skeys")
            time.sleep(1)
            hide_ime()
        tap("за 30 мин", exact=True, wait=1)
        shot("03c_ru_opisanie")
        p = scroll_to("Плавно нарастает")
        if p:
            shot("04_ru_zvuk")
        else:
            problems.append("нет раздела звука в редакторе")
        if tap("Мелодия телефона", exact=True, wait=3):
            shot("04a_ru_melodii")
            if tap("Маримба", exact=True, wait=3):
                check("встроенная мелодия")
                shot("04b_ru_marimba")
            else:
                problems.append("нет встроенной мелодии «Маримба»")
            music_picker_test()
            # Возвращаем «Маримбу», чтобы будильник сохранился с ней.
            tap("Мелодии", exact=True, wait=2)
            for _ in range(4):
                if find("Маримба", exact=True):
                    break
                shell(f"input swipe {W // 2} {int(H * 0.35)} {W // 2} {int(H * 0.75)} 350")
                time.sleep(1.5)
            tap("Маримба", exact=True, wait=2)
            tap("Назад", exact=True, wait=2)
        else:
            problems.append("не открылось окно выбора мелодии")
        if not tap("Сохранить", exact=True, wait=3):
            p = scroll_to("Сохранить")
            if p:
                shell(f"input tap {p[0]} {p[1]}")
                time.sleep(3)
        shot("04c_ru_posle_sohraneniya")
        if find("Gym · Пн–Пт", exact=True):
            log("описание будильника на главном экране есть")
        else:
            problems.append("описание будильника не видно в списке")
            log("на главном: " + " / ".join(texts()[:25]))
        share_sheet_test()
    else:
        problems.append("не открылся редактор будильника")
    check("редактор")

    # 3. Новости и «Ещё».
    open_tab("Новости")
    time.sleep(5)
    shot("05_ru_novosti")
    open_tab("Ещё")
    shot("06_ru_eshche")
    open_more("Ещё", "Темы")
    shot("07_ru_temy")
    for theme, name in (("Изумруд", "emerald"), ("Закат", "ember"), ("Сакура", "sakura"), ("Полночь", "midnight"),
                        ("Золото", "gold"), ("Уголь", "mono"), ("Океан", "ocean"), ("Ночь", "night")):
        open_more("Ещё", "Темы")
        p = scroll_to(theme)
        if not p:
            problems.append(f"нет темы «{theme}»")
            continue
        shell(f"input tap {p[0]} {p[1]}")
        time.sleep(2)
        open_tab("Будильники")
        time.sleep(2)
        shot(f"08_tema_{name}")
        if name == "ember":
            shell("input keyevent KEYCODE_HOME")
            time.sleep(3)
            shot("08b_vidzhet_zakat")
            shell(f"am start -W -n {PKG}/.ui.MainActivity")
            time.sleep(3)
    for t in ("Графит", "Светлая"):
        if find(t, exact=True):
            problems.append(f"тема «{t}» должна была исчезнуть")
    check("темы")
    for item, name in (("Цифры", "cifry"), ("Если тревога", "trevoga"), ("Погода", "pogoda"),
                       ("Telegram-каналы", "kanaly"), ("Версия и обновления", "versiya"), ("Готовность", "gotovnost")):
        if open_more("Ещё", item):
            shot(f"09_ru_{name}")
    # Как выключать будильник: превью каждого способа.
    if open_more("Ещё", "Как выключать будильник"):
        shot("09_ru_vyklyuchenie")
        for i, name in ((1, "iphone"), (2, "uderzhanie"), (3, "primer"), (4, "vstryahnut")):
            tries = find_all("Попробовать")
            if len(tries) <= i:
                p = scroll_to("Встряхнуть")
                tries = find_all("Попробовать")
            if len(tries) > i:
                x, y = tries[i]
                shell(f"input tap {x} {y}")
                time.sleep(3)
                shot(f"09v_ru_proba_{name}")
                shell("input keyevent KEYCODE_BACK")
                time.sleep(2)
            else:
                problems.append(f"нет «Попробовать» для способа {name}")
        check("способы выключения")
        # Для теста ставим «Как на iPhone» — проверим выключение свайпом.
        tap("Как на iPhone", exact=True, wait=2)
    # Часы: таймер, секундомер, мировое время.
    if open_tab("Часы"):
        time.sleep(2)
        shot("11t_ru_taimer")
        if tap("1 мин", exact=True, wait=3):
            shot("11t_ru_taimer_idet")
            if tap("Пауза", exact=True, wait=2):
                shot("11t_ru_taimer_pauza")
                if not tap("Продолжить", exact=True, wait=2):
                    problems.append("таймер: нет «Продолжить» на паузе")
            # Ждём звонка таймера (около минуты).
            rang = None
            for _ in range(45):
                rang = find("ВРЕМЯ ВЫШЛО", exact=True)
                if rang:
                    break
                time.sleep(2)
            if rang:
                shot("11t_ru_taimer_zvonit")
                log("таймер зазвонил: " + " / ".join(texts()[:8]))
                tap("Стоп", exact=True, wait=3)
                if find("ВРЕМЯ ВЫШЛО", exact=True):
                    problems.append("«Стоп» не выключил таймер")
            else:
                problems.append("таймер не зазвонил")
                log("на экране: " + " / ".join(texts()[:15]))
        else:
            problems.append("нет быстрого старта «1 мин»")
        open_tab("Часы")
        if tap("Секундомер", exact=True, wait=2):
            tap("Старт", exact=True, wait=2)
            tap("Круг", exact=True, wait=1.5)
            tap("Круг", exact=True, wait=1)
            tap("Пауза", exact=True, wait=1)
            shot("11s_ru_sekundomer")
            log("секундомер: " + " / ".join(texts()[:14]))
            if not find("Круг 2", exact=True):
                problems.append("секундомер: нет кругов")
            tap("Сброс", exact=True, wait=1)
        else:
            problems.append("нет переключателя «Секундомер»")
        check("таймер и секундомер")
        world_test()
    else:
        problems.append("нет вкладки «Часы»")

    # Контроль подъёма: включаем (спросить через 1 мин, ждать 30 с) — проверим на тестовом будильнике.
    wake_check = False
    if open_more("Ещё", "Контроль подъёма"):
        shot("09k_ru_kontrol")
        if tap("Спрашивать «Ты встал?»", exact=True, wait=2):
            tap("1 мин", exact=True, wait=1.5)
            tap("30 с", exact=True, wait=1.5)
            shot("09k_ru_kontrol_vkl")
            p = scroll_to("Попробовать")
            if p:
                shell(f"input tap {p[0]} {p[1]}")
                if wait_for("Ты встал?", 8):
                    shot("09k_ru_kontrol_proba")
                    tap("Я встал", exact=True, wait=2)
                    if find("Ты встал?", exact=True):
                        problems.append("«Я встал» не закрыл окно проверки")
                else:
                    problems.append("«Попробовать» не показал «Ты встал?»")
            wake_check = True
        else:
            problems.append("нет переключателя «Спрашивать «Ты встал?»»")
        check("контроль подъёма")
    else:
        problems.append("нет раздела «Контроль подъёма»")

    # Голос при звонке.
    global VOICE_CHECK
    if open_more("Ещё", "Голос при звонке"):
        time.sleep(3)
        shot("09_ru_golos")
        if tap("Говорить, когда звонит", exact=True, wait=2):
            shot("09_ru_golos_vkl")
            adb("logcat", "-c")
            if tap("Послушать", exact=True, wait=14):
                log("голос («Послушать»): " + (voice_log() or "в журнале ничего"))
            shot("09_ru_golos_poslushat")
            VOICE_CHECK = True
        else:
            problems.append("нет переключателя «Говорить, когда звонит»")
        check("голос")
    else:
        problems.append("нет раздела «Голос при звонке»")
    more_menu()
    if scroll_to("Удалить приложение"):
        shot("09_ru_udalit")
    else:
        problems.append("нет кнопки удаления")
    check("ещё")

    # 4. Тестовый будильник (русский), выключаем свайпом «как на iPhone».
    open_more("Ещё", "Проверка")
    adb("logcat", "-c")
    test_alarm("Тестовый будильник через минуту", "Разбудить сейчас", "Выключить", "10_ru", "Будильники", "Сегодня не будить")
    check("тестовый будильник")
    if wake_check:
        wake_check_test()
    lost_screen_test()
    if not (open_more("Ещё", "Как выключать будильник") and tap("Кнопки", exact=True, wait=2)):
        problems.append("не вернул способ выключения «Кнопки»")

    # 5. Украинский и английский: главный экран и «Ещё».
    set_lang("uk-UA")
    shot("11_uk_glavnyi")
    open_tab("Ще")
    shot("12_uk_shche")
    check("украинский")
    set_lang("en-US")
    open_tab("Alarms")
    time.sleep(3)
    shot("13_en_main")
    if tap("Mon–Fri", wait=3):
        shot("14_en_editor")
        if scroll_to("Gentle wake-up"):
            shot("15_en_sound")
        shell("input keyevent KEYCODE_BACK")
        time.sleep(2)
    else:
        problems.append("en: не открылся редактор")
    open_tab("More")
    shot("16_en_more")
    if open_more("More", "Themes", back="Back"):
        shot("17_en_themes")
    open_tab("Place")
    shot("18_en_place")
    if open_more("More", "Themes", back="Back"):
        p = scroll_to("Sakura")
        if p:
            shell(f"input tap {p[0]} {p[1]}")
            time.sleep(2)
            open_tab("Alarms")
            time.sleep(2)
            shot("18b_en_sakura")
            open_more("More", "Themes", back="Back")
            p = scroll_to("Night")
            if p:
                shell(f"input tap {p[0]} {p[1]}")
                time.sleep(2)
    open_more("More", "Test", back="Back")
    test_alarm("Test alarm in one minute", "Wake me now", "Dismiss", "19_en", "Alarms", "Don't wake me today",
               snooze_label="Snooze 5 min")
    check("английский")
    snooze_test()
    shot("20_konets")


def update_mode():
    """Прошлая версия находит обновление в релизе и ставит его поверх."""
    r = adb("install", "-r", APK, timeout=300)
    if "Success" not in r.stdout:
        problems.append("прошлая версия не встала: " + (r.stdout + r.stderr).strip()[-120:])
        return
    old = version()
    log(f"ОБНОВЛЕНИЕ: стоит прошлая версия {old}")
    grant()
    set_lang("ru-RU")
    # С 1.4 приложение само предлагает обновиться при входе.
    if wait_for("Позже", 20):
        shot("u1_okno")
        if not tap("Обновить", exact=True, wait=12):
            problems.append("обновление: в окне нет кнопки «Обновить»")
            return
        installer_and_check(old)
        return
    if not open_tab("Ещё"):
        problems.append("обновление: не открылась вкладка «Ещё»")
        return
    p = scroll_to("Проверить обновления")
    if not p:
        problems.append("обновление: нет кнопки «Проверить обновления»")
        return
    shell(f"input tap {p[0]} {p[1]}")
    time.sleep(8)
    p = scroll_to("Вышла версия") or scroll_to("Доступна версия")
    shot("u1_dostupno")
    if not p:
        problems.append(f"обновление: {old} не увидела новую версию")
        log("на экране: " + " / ".join(texts()[-20:]))
        return
    if not tap("Обновить", exact=True, wait=12):
        problems.append("обновление: нет кнопки «Обновить»")
        return
    installer_and_check(old)


def installer_and_check(old):
    shot("u2_ustanovshchik")
    log("окно установщика: " + " / ".join(texts()[:12]))
    for label in ("Update", "Обновить", "Install", "Установить"):
        if find(label, exact=True):
            tap(label, exact=True, wait=20)
            break
    new = version()
    log(f"ОБНОВЛЕНИЕ: было {old}, стало {new}")
    if not new or new == old:
        problems.append(f"обновление не установилось (осталась {old})")
    shell(f"am start -W -n {PKG}/.ui.MainActivity")
    time.sleep(6)
    shot("u3_posle")
    check("после обновления")


try:
    prepare()
    if MODE == "update":
        update_mode()
    elif os.environ.get("SMOKE_ONLY") == "ring":
        ring_mode()
    elif os.environ.get("SMOKE_ONLY") == "sound":
        sound_mode()
    else:
        check_mode()
except Exception as e:  # noqa: BLE001
    problems.append(f"скрипт проверки: {e!r}")
    log(f"ошибка скрипта: {e!r}")
finally:
    try:
        with open(os.path.join(OUT, "logcat.txt"), "w", encoding="utf-8") as f:
            f.write(adb("logcat", "-d", "-v", "time", timeout=60).stdout[-400_000:])
    except Exception:  # noqa: BLE001
        pass
    log("ИТОГ: " + ("всё работает" if not problems else "ПРОБЛЕМЫ: " + "; ".join(problems)))
    LOG.close()
    sys.exit(1 if problems else 0)
