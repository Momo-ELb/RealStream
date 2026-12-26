#!/usr/bin/env python3
"""Installe l'APK de release sur un émulateur Android TV et fait le premier lancement à la télécommande.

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
DOWN, OK = "20", "23"


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, text=True, errors="replace", timeout=120).stdout


def string(module, name):
    """Texte anglais, la langue de l'émulateur."""
    strings = ET.parse(f"{module}/src/main/res/values/strings.xml").getroot()
    return next(node.text for node in strings if node.get("name") == name).replace("\\'", "'")


def press(*keys):
    adb("shell", "input", "keyevent", *keys)


def screen():
    """Éléments affichés, tels qu'un lecteur d'écran les reçoit. Vide si l'écran bouge encore."""
    adb("shell", "rm", "-f", DUMP)
    adb("shell", "uiautomator", "dump", DUMP)
    try:
        return list(ET.fromstring(adb("exec-out", "cat", DUMP)).iter("node"))
    except ET.ParseError:
        return []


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
            sys.exit(f"::error::Attendu : {expected}. À l'écran : {shown}\n{adb('logcat', '-d', '-t', '150')}")


def wait_for_text(expected, text):
    wait_for(expected, lambda node: node.get("text") == text)


def has_focus(node, text):
    """Vrai si la télécommande est sur le bouton [text] ; le texte est un élément à l'intérieur du bouton."""
    return node.get("focused") == "true" and any(child.get("text") == text for child in node.iter("node"))


def launch():
    started = adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity",
                  "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LEANBACK_LAUNCHER")
    total = re.search(r"TotalTime: (\d+)", started)
    print(f"Lancement : {total[1]} ms" if total else started, flush=True)


def main(apk):
    subprocess.run(["adb", "install", "-r", apk], check=True)
    adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")  # l'accueil d'un émulateur neuf peut se figer
    adb("shell", "settings", "put", "global", "http_proxy", "127.0.0.1:9")  # personne n'y répond : « hors ligne »
    adb("logcat", "-b", "all", "-c")
    offline = string("core/designsystem", "message_offline")

    launch()
    wait_for_text("première ouverture", string("feature/torrents", "first_launch_title"))
    accept = string("feature/torrents", "first_launch_accept")
    for _ in range(12):
        press(*[DOWN] * 10)  # jusqu'en bas des textes, puis sur le bouton qui apparaît
        if any(has_focus(node, accept) for node in screen()):
            break
    wait_for("bouton « Accepter » sous la télécommande", lambda node: has_focus(node, accept))
    press(OK)
    wait_for_text("écran de connexion, sans réseau", offline)

    adb("shell", "am", "force-stop", PACKAGE)
    launch()
    wait_for_text("écran de connexion après une relance", offline)


if __name__ == "__main__":
    main(sys.argv[1])
