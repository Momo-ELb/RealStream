#!/usr/bin/env python3
"""Écrit `update.json`, joint à chaque release : ce que l'app installée lit pour proposer la nouvelle version (ADR-009).

Version, taille et empreinte viennent de l'APK. Les nouveautés sont la première partie de `changelog_content`, dans chaque
langue. Échoue si cette partie n'est pas celle de la version de l'APK : un `changelog_content` oublié annoncerait l'ancienne.
Échoue aussi si le tag n'est pas « v » suivi de la version : c'est par ce tag que l'app trouve l'APK.

Usage, depuis la racine du dépôt : python3 .github/scripts/update_info.py <app-release.apk> <update.json> [tag]
"""
import glob
import hashlib
import json
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

from apk_audit import tool

STRINGS = "feature/torrents/src/main/res/values*/strings.xml"


def version_of(apk):
    """(versionCode, versionName)"""
    badging = subprocess.run([tool("aapt2"), "dump", "badging", apk], check=True, capture_output=True, text=True).stdout
    code, name = re.search(r"versionCode='(\d+)' versionName='([^']+)'", badging).groups()
    return int(code), name


def latest_news():
    """{langue: (version, nouveautés)}, d'après la première partie de `changelog_content`."""
    news = {}
    for path in glob.glob(STRINGS):
        language = os.path.basename(os.path.dirname(path)).removeprefix("values").removeprefix("-") or "en"
        content = next(node.text for node in ET.parse(path).getroot() if node.get("name") == "changelog_content")
        content = content.replace("\\n", "\n").replace("\\'", "'").replace('\\"', '"')
        version, text = re.match(r"v([\d.]+)\s*\n(.+?)(?=\nv\d|\Z)", content, re.S).groups()
        news[language] = version, text.strip()
    return news


def describe(apk, news):
    code, name = version_of(apk)
    with open(apk, "rb") as file:
        content = file.read()
    return {"versionCode": code, "versionName": name, "size": len(content), "sha256": hashlib.sha256(content).hexdigest(), "news": news}


def main(apk, output, tag=None):
    news = latest_news()
    info = describe(apk, {language: text for language, (_, text) in sorted(news.items())})
    name = info["versionName"]
    if tag not in (None, f"v{name}"):
        sys.exit(f"::error::Le tag {tag} ne correspond pas à la version {name} de l'app")
    # « 1.4.0 » s'écrit « v1.4 » dans les nouveautés
    late = {language: version for language, (version, _) in news.items() if version not in (name, name.removesuffix(".0"))}
    if late:
        sys.exit(f"::error::changelog_content ne commence pas par la {name} : {late}")
    with open(output, "w", encoding="utf-8") as file:
        json.dump(info, file, ensure_ascii=False, indent=1)
    print(f"{output} : RealStream {name}, nouveautés en {len(news)} langues.")


if __name__ == "__main__":
    main(*sys.argv[1:])
