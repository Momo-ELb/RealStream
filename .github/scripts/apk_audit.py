#!/usr/bin/env python3
"""Contrôle de sécurité de l'APK de release, tel qu'il est distribué (après R8 et fusion des manifestes).

Échoue si l'APK est débogable, demande une permission ou ouvre un composant hors liste, contient une clé ou un
keystore, garde les logs de debug, embarque une bibliothèque native qui n'est pas alignée sur 16 Ko, ou n'a pas une
signature v2 au moins.

Avec --publication, échoue aussi si l'APK n'est pas signé avec la clé permanente de RealStream : Android refuserait
d'installer la version suivante par-dessus.

Usage : python3 .github/scripts/apk_audit.py app/build/outputs/apk/release/app-release.apk [--publication]
"""
import glob
import os
import re
import struct
import subprocess
import sys
import zipfile

PACKAGE = "be.streaming.realstream"

PERMISSIONS = {
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",  # Media3
    "android.permission.WAKE_LOCK",  # Media3
    "android.permission.REQUEST_INSTALL_PACKAGES",  # mise à jour de l'app par elle-même (ADR-009)
    "android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION",
    "com.android.providers.tv.permission.READ_EPG_DATA",  # ligne « Continuer à regarder »
    "com.android.providers.tv.permission.WRITE_EPG_DATA",
    f"{PACKAGE}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",  # androidx.core, interne
}
EXPORTED = {
    f"{PACKAGE}.MainActivity",
    "androidx.profileinstaller.ProfileInstallReceiver",  # réservé au système (permission DUMP)
}
COMPONENTS = ("activity", "activity-alias", "service", "receiver", "provider")
SECRETS = {
    "clé privée": rb"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----",
    "clé Google": rb"AIza[0-9A-Za-z_-]{35}",
    "jeton GitHub": rb"gh[pousr]_[0-9A-Za-z]{36}",
    "clé AWS": rb"AKIA[0-9A-Z]{16}",
}
FORBIDDEN_FILES = re.compile(r"\.(jks|keystore|p12|pfx|pem|env)$|(^|/)(local|keystore)\.properties$", re.I)
# Extraits de messages Log.d : R8 doit les avoir retirés.
DEBUG_LOGS = ("Credentials obtenus", "cache MISS", "/torrents page=")
NATIVE_64_BITS = re.compile(r"lib/(arm64-v8a|x86_64)/.+\.so$")
PAGE_16_KB = 16 * 1024
PT_LOAD = 1  # type d'un segment ELF chargé en mémoire
# Empreinte SHA-256 du certificat de la clé permanente. Elle est publique : on la lit dans chaque APK.
RELEASE_CERTIFICATE = "fe7958293718678c4c20659305fd17f53ee1ee5d5fc61667ded693db9961081b"


def tool(name):
    home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or ""
    found = sorted(glob.glob(os.path.join(home, "build-tools", "*", name)))
    if not found:
        sys.exit(f"::error::{name} introuvable dans {home}/build-tools")
    return found[-1]


def run(*args):
    return subprocess.run(args, check=True, capture_output=True, text=True).stdout


def manifest_tags(apk):
    """(balise, attributs) pour chaque élément du manifeste fusionné."""
    tree = run(tool("aapt2"), "dump", "xmltree", "--file", "AndroidManifest.xml", apk)
    for block in re.split(r"\n\s*(?=E: )", tree):
        tag = re.match(r"\s*E: (\S+)", block)
        if tag:
            yield tag[1], dict(re.findall(r"A: (?:\S+:)?(\w+)\(0x\w+\)=\"?([^\"\s]+)", block))


def manifest_problems(apk):
    tags = list(manifest_tags(apk))
    if not any(attributes.get("name") == f"{PACKAGE}.MainActivity" for _, attributes in tags):
        yield "manifeste illisible : MainActivity introuvable"
    application = next((attributes for tag, attributes in tags if tag == "application"), {})
    for flag in ("debuggable", "testOnly", "usesCleartextTraffic"):
        if application.get(flag) == "true":
            yield f"l'application est marquée {flag}"
    requested = {attributes["name"] for tag, attributes in tags if tag == "uses-permission"}
    for name in sorted(requested - PERMISSIONS):
        yield f"permission hors liste : {name}"
    exported = {attributes["name"] for tag, attributes in tags
                if tag in COMPONENTS and attributes.get("exported") == "true"}
    for name in sorted(exported - EXPORTED):
        yield f"composant ouvert aux autres apps : {name}"


def entry_problems(entry, data):
    if FORBIDDEN_FILES.search(entry):
        yield f"fichier interdit : {entry}"
    for label, pattern in SECRETS.items():
        if re.search(pattern, data):
            yield f"{label} dans {entry}"
    if entry.endswith(".dex"):
        for log in DEBUG_LOGS:
            if log.encode() in data:
                yield f"log de debug encore présent dans {entry} : « {log} »"
    if NATIVE_64_BITS.match(entry) and segment_alignment(data) < PAGE_16_KB:
        yield f"{entry} n'est pas alignée sur 16 Ko : les téléphones à pages de 16 Ko ne pourraient pas la charger"


def segment_alignment(elf):
    """Plus petit alignement des segments chargés en mémoire d'une bibliothèque ELF 64 bits."""
    table, = struct.unpack_from("<Q", elf, 32)
    size, count = struct.unpack_from("<HH", elf, 54)
    headers = [table + index * size for index in range(count)]
    return min(struct.unpack_from("<Q", elf, header + 48)[0] for header in headers
               if struct.unpack_from("<I", elf, header)[0] == PT_LOAD)


def content_problems(apk):
    with zipfile.ZipFile(apk) as archive:
        for entry in archive.namelist():
            yield from entry_problems(entry, archive.read(entry))


def stale_checks():
    """Un message de debug réécrit dans le code rendrait le contrôle ci-dessus aveugle."""
    code = "".join(open(source, encoding="utf-8").read() for source in glob.glob("*/**/src/main/**/*.kt", recursive=True))
    for log in DEBUG_LOGS:
        if log not in code:
            yield f"« {log} » n'est plus dans le code : mettre DEBUG_LOGS à jour dans {os.path.basename(__file__)}"


def signature_problems(apk, published):
    output = run(tool("apksigner"), "verify", "--verbose", "--print-certs", apk)
    if not re.search(r"using v[23] scheme .*: true", output):
        yield "aucune signature v2 ou v3"
    certificates = set(re.findall(r"certificate SHA-256 digest: (\w+)", output))
    if not certificates:
        yield "certificat de signature illisible"
    elif published and certificates != {RELEASE_CERTIFICATE}:
        yield f"signé avec une autre clé que celle de RealStream : {', '.join(sorted(certificates))}"


def main():
    apk, published = sys.argv[1], "--publication" in sys.argv[2:]
    problems = [*manifest_problems(apk), *content_problems(apk), *stale_checks(), *signature_problems(apk, published)]
    for problem in problems:
        print(f"::error::{problem}")
    if problems:
        sys.exit(1)
    print(f"{os.path.basename(apk)} : aucun problème de sécurité ({os.path.getsize(apk) / 1e6:.1f} Mo).")


if __name__ == "__main__":
    main()
