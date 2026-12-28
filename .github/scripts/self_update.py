#!/usr/bin/env python3
"""Fait se mettre à jour l'app de release sur un émulateur, comme le ferait un utilisateur (ADR-009).

Sans cette fonction, un appareil resterait à jamais sur sa version : elle est donc essayée en entier, avec les vrais réglages et
les vraies questions d'Android. Un serveur local joue GitHub ; il sert aussi de proxy à l'émulateur et refuse tout le reste, donc
rien ne part vers internet. L'annonce est cherchée sur l'écran de connexion, faute de compte Real-Debrid.

Une image de chaque écran est gardée dans `captures/`.

Usage, depuis la racine du dépôt : python3 .github/scripts/self_update.py <app.apk> <version suivante.apk>
L'app est compilée avec -PreleasesUrl=http://10.0.2.2:8000/, les deux avec la même clé.
"""
import json
import os
import re
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit

from release_smoke import (DOWN, OK, PACKAGE, UP, adb, app_log, has_focus, install_and_open, is_television, launch, press, screen, shows,
                           string, tap, wait_for, wait_for_text)
from update_info import describe

PORT = 8000
RIGHT, BACK = "22", "4"
NEWS = "Test news"


class FakeGitHub(BaseHTTPRequestHandler):
    """Les fichiers d'une release. L'émulateur passe par ici comme par un proxy : il demande des adresses entières."""
    files = {}

    def do_GET(self):
        content = self.files.get(urlsplit(self.path).path)
        if content is None:
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header("Content-Length", str(len(content)))
        self.end_headers()
        for start in range(0, len(content), 1 << 20):
            self.wfile.write(content[start:start + (1 << 20)])
            time.sleep(0.2)  # le temps de voir l'avancement

    def log_message(self, *_):
        """Muet : Android cherche sans cesse à joindre Google."""


def serve(apk):
    info = describe(apk, {"en": f"• {NEWS}"})
    with open(apk, "rb") as file:
        FakeGitHub.files = {
            "/latest/download/update.json": json.dumps(info).encode(),
            f"/download/v{info['versionName']}/app-release.apk": file.read(),
        }
    threading.Thread(target=ThreadingHTTPServer(("", PORT), FakeGitHub).serve_forever, daemon=True).start()
    print(f"Version suivante : {info['versionName']} ({info['versionCode']}), {info['size'] / 1e6:.1f} Mo", flush=True)
    return info


def wait_for_network(timeout=90):
    """Un émulateur qui vient de démarrer n'a pas encore de réseau. L'app chercherait en vain, et pas avant d'être rouverte."""
    deadline = time.monotonic() + timeout
    while True:
        answer = adb("shell", f"printf 'GET / HTTP/1.0\\r\\n\\r\\n' | nc -w 3 10.0.2.2 {PORT} 2>&1")
        if answer.startswith("HTTP/"):
            print("✓ réseau de l'émulateur", flush=True)
            return
        if time.monotonic() > deadline:
            sys.exit(f"::error::L'émulateur ne joint pas le serveur local : {answer}")
        time.sleep(1)


def text(name, *values):
    """Texte anglais de l'app, complété par [values]."""
    result = string("feature/torrents", name)
    for value in values:
        result = result.replace("%s", value, 1)
    return result


def capture(name):
    os.makedirs("captures", exist_ok=True)
    image = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout
    with open(f"captures/{len(os.listdir('captures')) + 1:02}-{name}.png", "wb") as file:
        file.write(image)


def still_screen(attempts=5):
    """L'écran, une fois qu'il ne bouge plus : screen() ne rend rien tant qu'il bouge."""
    for _ in range(attempts):
        nodes = screen()
        if nodes:
            return nodes
        time.sleep(1)
    return []


def choose(label, *keys):
    """Choisit le bouton [label] : à la télécommande, qui le cherche avec [keys], ou au doigt."""
    if not is_television():
        tap(next(node for node in screen() if shows(node, label)))
        return
    for key in (None, *keys):
        if key:
            press(key)
        if any(has_focus(node, label) for node in still_screen()):
            press(OK)
            return
    # Une page qui s'ouvre donne le focus à son premier bouton : sur un émulateur lent, il arrive après elle
    if not keys:
        wait_for(f"« {label} » sous la télécommande", lambda node: has_focus(node, label), timeout=20)
        press(OK)
        return
    sys.exit(f"::error::« {label} » n'est pas atteint à la télécommande")


def is_in_front():
    """Vrai si l'app est devant. Se lit même quand l'écran bouge, pendant un téléchargement par exemple : screen(), lui, attend."""
    return any("mCurrentFocus" in line and f"{PACKAGE}/" in line for line in adb("shell", "dumpsys", "window").splitlines())


def allow_in_settings():
    """Donne l'autorisation dans les réglages d'Android, puis revient."""
    wait_for("réglages d'Android", lambda node: "settings" in node.get("package", "") and node.get("text"))
    capture("reglages-android")
    if is_television():
        choose("RealStream", *[DOWN] * 30)
    else:
        tap(next(node for node in screen() if node.get("text") == "Allow from this source"))
    time.sleep(2)
    capture("reglages-android-autorise")
    for _ in range(5):
        press(BACK)
        time.sleep(3)
        if is_in_front():
            return
    sys.exit("::error::Retour ne ramène pas des réglages à l'app")


def installed_version():
    return int(re.search(r"versionCode=(\d+)", adb("shell", "dumpsys", "package", PACKAGE))[1])


def confirm_if_asked(version_code, timeout=180):
    """Répond oui à la question d'Android, s'il la pose, et attend la nouvelle version. Renvoie vrai s'il l'a posée."""
    deadline = time.monotonic() + timeout
    asked = False
    while installed_version() != version_code:
        if time.monotonic() > deadline:
            capture("bloque")
            shown = [node.get("text") for node in screen() if node.get("text")]
            sys.exit(f"::error::La version {version_code} n'est pas installée. À l'écran : {shown}\n{app_log()}")
        yes = next((node for node in screen() if "packageinstaller" in node.get("package", "")
                    and node.get("clickable") == "true" and node.get("text", "").lower() in ("install", "update")), None)
        if yes is not None and not asked:
            capture("question-android")
            tap(yes)
            asked = True
            capture("question-android-oui")
        time.sleep(1)
    return asked


def main(current, following):
    info = serve(following)
    version = info["versionName"]
    wait_for_network()
    install_and_open(current, proxy=f"10.0.2.2:{PORT}")
    before = installed_version()
    print(f"Version installée : {before}", flush=True)

    update = text("update_label")
    wait_for("annonce de la mise à jour", lambda node: shows(node, update))
    capture("annonce")
    choose(update, UP, UP, RIGHT)
    wait_for_text(f"la {version} est proposée", text("update_offer", version))
    capture("proposee")

    choose(text("update_start"))
    wait_for_text("autorisation demandée", text("update_permission"))
    capture("autorisation")
    choose(text("update_open_settings"))
    allow_in_settings()
    capture("retour")

    # Rien à toucher en revenant : la mise à jour commence d'elle-même
    asked = confirm_if_asked(info["versionCode"])
    print(f"✓ RealStream {before} remplacée par {info['versionCode']}, {'après une question' if asked else 'sans question'} d'Android", flush=True)

    launch()
    wait_for("la nouvelle version s'ouvre", lambda node: node.get("package") == PACKAGE)
    if any(node.get("text") == string("feature/torrents", "first_launch_title") for node in screen()):
        sys.exit("::error::La mise à jour a effacé les données de l'app")
    capture("nouvelle-version")


if __name__ == "__main__":
    main(*sys.argv[1:])
