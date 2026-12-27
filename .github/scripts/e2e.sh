#!/bin/bash
# Lance les parcours sur l'émulateur déjà démarré, et laisse le verdict à la suite du job :
# TESTS_FAILED si un parcours échoue, EMULATOR_DIED si l'émulateur s'est éteint en route (lui seul donne droit à un second essai).
adb shell settings put global window_animation_scale 0
# Au premier plein écran, Android couvre le lecteur d'un mode d'emploi
adb shell settings put secure immersive_mode_confirmations confirmed
# L'accueil d'un émulateur neuf peut se figer : le message d'Android prendrait les touches
adb shell settings put global hide_error_dialogs 1
# Au fil de l'eau : si l'émulateur se fige, on sait quand même où il en était
nohup adb logcat -v time AndroidRuntime:E TestRunner:* System.err:W '*:S' > logcat.txt 2>&1 &

EMULATOR_DIED=0
TESTS_FAILED=0
if ! ./gradlew :app:connectedDebugAndroidTest --no-daemon --stacktrace; then
  if [ "$(adb get-state 2>/dev/null)" = device ]; then TESTS_FAILED=1; else EMULATOR_DIED=1; fi
fi
[ "$EMULATOR_DIED" = 0 ] || echo "::warning::L'émulateur s'est éteint pendant les tests"
printf 'EMULATOR_DIED=%s\nTESTS_FAILED=%s\n' "$EMULATOR_DIED" "$TESTS_FAILED" >> "$GITHUB_ENV"
