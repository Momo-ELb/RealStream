#!/usr/bin/env python3
"""Pilote le serveur SonarQube jetable de `.github/workflows/sonarqube.yml` (aucun compte, aucun secret du dépôt).

  sonarqube.py setup            attend le serveur, choisit les règles et la quality gate, écrit le jeton d'analyse
                                dans le fichier désigné par SONAR_TOKEN_FILE
  sonarqube.py report <dossier> écrit issues.json et summary.md, échoue si la quality gate n'est pas passée
"""
import base64
import json
import os
import secrets
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

HOST = os.environ.get("SONAR_HOST_URL", "http://localhost:9000")
PROJECT = "realstream"
TOKEN_FILE = os.environ["SONAR_TOKEN_FILE"]
PASSWORD_FILE = TOKEN_FILE + ".admin"

# Règles les plus complètes fournies par SonarQube (bugs, vulnérabilités et bonnes pratiques) quand elles existent.
PROFILE = "Sonar way comprehensive"

# Remarques acceptées pour tout le projet, avec la raison.
ACCEPTED = {
    "kotlin:S6474": "Un fichier d'empreintes bloquerait chaque PR Dependabot ; OSV vérifie déjà les dépendances.",
}

# Quality gate sur tout le code : (mesure, opérateur d'échec, seuil, libellé). Aucune faille ni aucun bug ; pour le reste,
# le niveau du 22/12/2026 sert de plancher : il peut s'améliorer (resserrer alors le seuil), pas se dégrader.
GATE = [
    ("software_quality_security_issues", "GT", "0", "Failles de sécurité"),
    ("software_quality_reliability_issues", "GT", "0", "Bugs"),
    ("software_quality_blocker_issues", "GT", "0", "Problèmes bloquants"),
    ("software_quality_high_issues", "GT", "2", "Problèmes graves"),  # PlayerScreen et HomeScreen : trop longs
    ("coverage", "LT", "40", "Couverture de code (%)"),
    ("duplicated_lines_density", "GT", "3", "Code dupliqué (%)"),
]
INFO = [
    ("software_quality_maintainability_issues", "Bonnes pratiques à revoir (non bloquant)"),
    ("security_hotspots", "Points sensibles à relire (non bloquant)"),
    ("ncloc", "Lignes de code analysées"),
]


def call(method, path, admin=None, **params):
    data = urllib.parse.urlencode(params)
    url = f"{HOST}/api/{path}" + (f"?{data}" if method == "GET" and data else "")
    request = urllib.request.Request(url, data=data.encode() if method == "POST" else None, method=method)
    if admin:
        request.add_header("Authorization", "Basic " + base64.b64encode(f"admin:{admin}".encode()).decode())
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            body = response.read()
    except urllib.error.HTTPError as error:
        sys.exit(f"::error::SonarQube {path} : HTTP {error.code} {error.read().decode(errors='replace')[:300]}")
    return json.loads(body) if body else {}


def wait_until_up():
    deadline = time.time() + 300
    while time.time() < deadline:
        try:
            with urllib.request.urlopen(f"{HOST}/api/system/status", timeout=5) as response:
                if json.load(response)["status"] == "UP":
                    return
        except (OSError, ValueError):
            pass  # le serveur démarre encore
        time.sleep(5)
    sys.exit("::error::SonarQube n'a pas démarré en 5 minutes.")


def write_private(path, text):
    with open(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), "w", encoding="utf-8") as file:
        file.write(text)


def setup():
    wait_until_up()
    password = "Aa1!" + secrets.token_urlsafe(24)
    call("POST", "users/change_password", "admin", login="admin", previousPassword="admin", password=password)
    write_private(PASSWORD_FILE, password)

    for profile in call("GET", "qualityprofiles/search", password)["profiles"]:
        if profile["name"] == PROFILE:
            call("POST", "qualityprofiles/set_default", password, qualityProfile=PROFILE, language=profile["language"])

    call("POST", "qualitygates/create", password, name=PROJECT)
    for condition in call("GET", "qualitygates/show", password, name=PROJECT).get("conditions", []):
        call("POST", "qualitygates/delete_condition", password, id=condition["id"])
    for metric, operator, threshold, _ in GATE:
        call("POST", "qualitygates/create_condition", password,
             gateName=PROJECT, metric=metric, op=operator, error=threshold)
    call("POST", "qualitygates/set_as_default", password, name=PROJECT)

    token = call("POST", "user_tokens/generate", password, name="ci", type="GLOBAL_ANALYSIS_TOKEN")["token"]
    write_private(TOKEN_FILE, token)


def wait_for_analysis(password):
    for _ in range(60):
        activity = call("GET", "ce/component", password, component=PROJECT)
        if not activity["queue"] and "current" in activity:
            if activity["current"]["status"] != "SUCCESS":
                sys.exit(f"::error::Analyse SonarQube : {activity['current']['status']}")
            return
        time.sleep(2)
    sys.exit("::error::L'analyse SonarQube n'a pas fini en 2 minutes.")


def all_issues(password):
    issues, page = [], 1
    while True:
        result = call("GET", "issues/search", password, components=PROJECT, resolved="false", ps=500, p=page)
        issues += result["issues"]
        if len(issues) >= result["paging"]["total"] or not result["issues"]:
            return issues
        page += 1


def accept_known_issues(password):
    for rule, reason in ACCEPTED.items():
        for issue in call("GET", "issues/search", password, components=PROJECT, resolved="false", rules=rule)["issues"]:
            call("POST", "issues/add_comment", password, issue=issue["key"], text=reason)
            call("POST", "issues/do_transition", password, issue=issue["key"], transition="accept")


def report(folder):
    with open(PASSWORD_FILE, encoding="utf-8") as file:
        password = file.read()
    wait_for_analysis(password)
    accept_known_issues(password)
    metrics = ",".join([metric for metric, *_ in GATE] + [metric for metric, _ in INFO])
    measures = {
        measure["metric"]: measure["value"]
        for measure in call("GET", "measures/component", password, component=PROJECT,
                            metricKeys=metrics)["component"]["measures"]
    }
    gate = call("GET", "qualitygates/project_status", password, projectKey=PROJECT)["projectStatus"]
    status = {condition["metricKey"]: condition["status"] for condition in gate["conditions"]}
    issues = all_issues(password)

    lines = [f"## SonarQube : {'✅ quality gate passée' if gate['status'] == 'OK' else '❌ quality gate non passée'}", "",
             "| Contrôle | Résultat | Limite | |", "|---|---|---|---|"]
    for metric, operator, threshold, label in GATE:
        limit = f"{'au plus' if operator == 'GT' else 'au moins'} {threshold}"
        # Une mesure absente du rapport échoue : elle signale une analyse incomplète, pas un code parfait.
        mark = "✅" if status.get(metric) == "OK" and metric in measures else "❌"
        lines.append(f"| {label} | {measures.get(metric, 'absent')} | {limit} | {mark} |")
    lines += [f"| {label} | {measures.get(metric, 'absent')} | | |" for metric, label in INFO]

    lines += ["", f"<details><summary>{len(issues)} remarques</summary>", "", "| Gravité | Règle | Fichier | Message |", "|---|---|---|---|"]
    order = ["BLOCKER", "CRITICAL", "MAJOR", "MINOR", "INFO"]
    for issue in sorted(issues, key=lambda i: (order.index(i["severity"]), i["component"])):
        place = issue["component"].partition(":")[2] + (f":{issue['line']}" if "line" in issue else "")
        message = issue["message"].replace("|", "\\|")
        lines.append(f"| {issue['severity']} | {issue['rule']} | {place} | {message} |")
    lines += ["", "</details>", ""]

    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(folder, "issues.json"), "w", encoding="utf-8") as file:
        json.dump(issues, file, ensure_ascii=False, indent=1)
    with open(os.path.join(folder, "summary.md"), "w", encoding="utf-8") as file:
        file.write("\n".join(lines))
    print("\n".join(lines))
    if gate["status"] != "OK" or any(metric not in measures for metric, *_ in GATE):
        sys.exit("::error::Quality gate SonarQube non passée (détail dans le résumé du job).")


if __name__ == "__main__":
    if sys.argv[1:] == ["setup"]:
        setup()
    elif len(sys.argv) == 3 and sys.argv[1] == "report":
        report(sys.argv[2])
    else:
        sys.exit(__doc__)
