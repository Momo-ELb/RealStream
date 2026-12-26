#!/usr/bin/env python3
"""Installe l'APK de release sur un émulateur et fait le premier lancement : à la télécommande sur un téléviseur, au doigt sinon.

Les tests E2E tournent sur l'APK de debug. Dans la release, R8 retire et renomme du code : un oubli dans
`proguard-rules.pro` ne se voit qu'au lancement, chez l'utilisateur. Ici : textes légaux à lire et à accepter, écran de
connexion, puis relance, qui relit les préférences chiffrées. Sans réseau : rien ne part vers le vrai Real-Debrid.

Usage, depuis la racine du dépôt : python3 .github/scripts/release_smoke.py app/build/outputs/apk/release/app-release.apk
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "be.streaming.realstream"
DUMP = "/sdcard/ecran.xml"
UP, DOWN, OK = "19", "20", "23"


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, text=True, errors="replace", timeout=120).stdout


def string(module, name):
    """Texte anglais, la langue de l'émulateur."""
    strings = ET.parse(f"{module}/src/main/res/values/strings.xml").getroot()
    return next(node.text for node in strings if node.get("name") == name).replace("\\'", "'")


def press(*keys):
    adb("shell", "input", "keyevent", *keys)


def tap(node):
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))


def screen():
    """Éléments affichés, tels qu'un lecteur d'écran les reçoit. Vide si l'écran bouge encore."""
    adb("shell", "rm", "-f", DUMP)
    adb("shell", "uiautomator", "dump", DUMP)
    try:
        return list(ET.fromstring(adb("exec-out", "cat", DUMP)).iter("node"))
    except ET.ParseError:
        return []


def app_log():
    """Ce que l'app a écrit dans le journal d'Android ; tout le journal si elle ne tourne plus."""
    process = adb("shell", "pidof", PACKAGE).strip()
    return adb("logcat", "-d", "-t", "200", *([f"--pid={process}"] if process else []))


def wait_for(expected, found, timeout=60):
    deadline = time.monotonic() + timeout
    while True:
        crash = adb("logcat", "-d", "-b", "crash")
        if PACKAGE in crash:
            sys.exit(f"::error::La release plante au lancement\n{crash[-6000:]}")
        nodes = screen()
        if any(found(node) for node in nodes):
            print(f"✓ {expected}", flush=True)
            return
        if time.monotonic() > deadline:
            shown = [node.get("text")[:80] for node in nodes if node.get("text")]
            sys.exit(f"::error::Attendu : {expected}. À l'écran : {shown}\n{app_log()}")


def wait_for_text(expected, text):
    wait_for(expected, lambda node: node.get("text") == text)


def shows(node, text):
    """Vrai si [text] est écrit sur ce bouton ; le texte est un élément à l'intérieur du bouton."""
    return node.get("clickable") == "true" and any(child.get("text") == text for child in node.iter("node"))


def has_focus(node, text):
    """Vrai si la télécommande est sur le bouton [text] ; le texte est un élément à l'intérieur du bouton."""
    return node.get("focused") == "true" and any(child.get("text") == text for child in node.iter("node"))


def accept_with_the_remote(text):
    for _ in range(12):
        press(*[DOWN] * 10)  # jusqu'en bas des textes, puis sur le bouton qui apparaît
        if any(has_focus(node, text) for node in screen()):
            break
    wait_for("bouton « Accepter » sous la télécommande", lambda node: has_focus(node, text))
    press(OK)


def accept_with_a_finger(text):
    """Tant que la page glisse encore, un appui ne fait que l'arrêter : on appuie jusqu'à ce que le bouton s'en aille."""
    found = False
    for _ in range(40):
        nodes = screen()
        button = next((node for node in nodes if shows(node, text)), None)
        if button is not None:
            found = True
            tap(button)
            time.sleep(3)  # le temps d'ouvrir l'écran suivant, pour ne rien y toucher
        elif not found:
            adb("shell", "input", "swipe", "500", "1700", "500", "300", "150")
        elif nodes:
            print("✓ bouton « Accepter » au bout des textes", flush=True)
            return
    sys.exit("::error::Le bouton « Accepter » n'est jamais atteint, ou ne répond pas")


def is_television():
    return "android.software.leanback" in adb("shell", "pm", "list", "features")


def launch():
    category = "LEANBACK_LAUNCHER" if is_television() else "LAUNCHER"
    started = adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity",
                  "-a", "android.intent.action.MAIN", "-c", f"android.intent.category.{category}")
    total = re.search(r"TotalTime: (\d+)", started)
    print(f"Lancement : {total[1]} ms" if total else started, flush=True)


def install_and_open(apk, proxy):
    """Installe [apk] et fait la première ouverture, jusqu'à l'écran de connexion. Tout ce que l'app demande passe par [proxy]."""
    subprocess.run(["adb", "install", "-r", apk], check=True)
    adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")  # l'accueil d'un émulateur neuf peut se figer
    adb("shell", "settings", "put", "global", "http_proxy", proxy)
    adb("logcat", "-b", "all", "-c")
    launch()
    wait_for_text("première ouverture", string("feature/torrents", "first_launch_title"))
    accept = accept_with_the_remote if is_television() else accept_with_a_finger
    accept(string("feature/torrents", "first_launch_accept"))


def main(apk):
    offline = string("core/designsystem", "message_offline")
    install_and_open(apk, proxy="127.0.0.1:9")  # personne n'y répond : « hors ligne »
    wait_for_text("écran de connexion, sans réseau", offline)

    adb("shell", "am", "force-stop", PACKAGE)
    launch()
    wait_for_text("écran de connexion après une relance", offline)


if __name__ == "__main__":
    main(sys.argv[1])
