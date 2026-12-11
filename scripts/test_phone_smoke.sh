#!/usr/bin/env bash
# phone_smoke.sh against a fake adb (no phone): pre-checks, --press-play, the world-wait poll and --dry-run.
# Run: scripts/test_phone_smoke.sh
set -uo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
mkdir -p "$T/bin"
touch "$T/app.apk"
python3 -c "import sys; sys.path.insert(0, '$HERE'); import test_beacon_decode as t; open('$T/blank.png', 'wb').write(t.png([[t.GROUND] * 64 for _ in range(36)]))"

# State lives in files under $T/s: focus, focus_after (after am start), size, ui (dump), bits (one logcat value per call).
cat >"$T/bin/adb" <<'EOF'
#!/usr/bin/env bash
S=$STUB/s
shift 2
case "$*" in
	get-state) echo device ;;
	"shell dumpsys power") printf '  mWakefulness=Awake\n  mWakefulness=Awake\n' ;;
	*resolve-activity*) printf 'priority=0\ncom.sec.android.app.launcher/.activities.LauncherActivity\n' ;;
	"shell dumpsys window") echo "  mCurrentFocus=Window{1 u0 $(cat "$S/focus")}" ;;
	"shell dumpsys window displays") echo "init=1440x3120 cur=$(cat "$S/size") app=x" ;;
	"shell dumpsys package app.wowforeverytouch") echo "    versionName=1.5.0-forevergo.45" ;;
	"shell am start"*) [[ -f $S/focus_after ]] && cp "$S/focus_after" "$S/focus" ;;
	"exec-out uiautomator dump /dev/tty") cat "$S/ui"; echo "UI hierchary dumped to: /dev/tty" ;;
	"shell input tap"*) echo "${*:4}" >>"$S/taps" ;;
	"logcat -d -s BeaconReader:I") [[ -f $S/taps || ! -f $S/ui ]] && echo "I BeaconReader: first frame 960x540 stride=960" ;;
	"logcat -d -s BeaconReader:D")
		n=$(cat "$S/n" 2>/dev/null || echo 0)
		echo $((n + 1)) >"$S/n"
		v=$(sed -n "$((n + 1))p" "$S/bits")
		[[ -z $v ]] && v=$(tail -1 "$S/bits")
		[[ -n $v ]] && echo "D BeaconReader: bits=$v" ;;
	"exec-out screencap -p") cat "$(cat "$S/screen")" ;;
	*) ;;
esac
exit 0
EOF
chmod +x "$T/bin/adb"
export PATH="$T/bin:$PATH" STUB=$T SMOKE_POLL=0 SMOKE_SETTLE=0

PLAY='<?xml version="1.0"?><hierarchy rotation="1"><node package="app.wowforeverytouch" clickable="false" enabled="true" bounds="[0,0][3120,1440]"><node package="app.wowforeverytouch" text="" clickable="CLICK" enabled="true" bounds="[400,1200][880,1300]"><node package="app.wowforeverytouch" text="Play" clickable="false" enabled="true" bounds="[600,1230][680,1270]"/></node></node></hierarchy>'
APP=app.wowforeverytouch/app.gamenative.MainActivity
fails=0

# scenario NAME EXPECTED_EXIT "OUTPUT GREP" [phone_smoke args...]; state is set by the caller in $T/s beforehand.
reset() {
	rm -rf "$T/s"
	mkdir -p "$T/s"
	echo "$APP" >"$T/s/focus"
	echo 3120x1440 >"$T/s/size"
	echo "$T/blank.png" >"$T/s/screen"
	: >"$T/s/bits"
}
check() {
	local name=$1 want=$2 grep=$3 out code
	shift 3
	out=$("$HERE/phone_smoke.sh" SER "$T/app.apk" --out "$T/out" --wait 10 --world-wait 0 "$@" 2>&1)
	code=$?
	if [[ $code == "$want" ]] && grep -q -- "$grep" <<<"$out"; then echo "ok   $name"; return; fi
	echo "FAIL $name (exit $code, want $want; no \"$grep\")"
	sed 's/^/     /' <<<"$out"
	fails=$((fails + 1))
}

reset; check "dry-run prints the Play tap" 0 "input tap <Play" --dry-run --press-play
reset; echo 1440x3120 >"$T/s/size"; check "portrait refused" 1 "REFUSE: display is portrait"
reset; echo com.android.chrome/.Main >"$T/s/focus"; check "other app refused" 1 "REFUSE: another app is in front"

reset; echo "${PLAY/CLICK/true}" >"$T/s/ui"; printf 'null\nnull\n180001\n' >"$T/s/bits"
check "press Play, then beacon active" 0 "beacon (logcat): bits=0x180001 active=1" --press-play --world-wait 30
[[ $(cat "$T/s/taps" 2>/dev/null) == "640 1250" ]] && echo "ok   tapped the Play button centre once" || { echo "FAIL tap was: $(cat "$T/s/taps" 2>/dev/null)"; fails=$((fails + 1)); }

reset; echo "${PLAY/CLICK/true}" >"$T/s/ui"; echo com.google.android.permissioncontroller/.GrantPermissionsActivity >"$T/s/focus_after"
check "permission prompt: waits, never taps" 1 "not pressing Play: .*permissioncontroller" --press-play
[[ ! -f $T/s/taps ]] && echo "ok   no tap on the permission prompt" || { echo "FAIL tapped the prompt"; fails=$((fails + 1)); }

reset; echo "${PLAY/CLICK/false}" >"$T/s/ui"; check "disabled Play: no tap" 1 "no game window" --press-play
reset; echo "${PLAY/CLICK/true}" >"$T/s/ui"; check "without --press-play: no tap" 1 "Press Play yourself"
[[ ! -f $T/s/taps ]] && echo "ok   no tap without --press-play" || { echo "FAIL tapped without --press-play"; fails=$((fails + 1)); }

reset; check "no beacon: still at login" 1 "still at login/character select"
reset; echo 80000 >"$T/s/bits"; check "beacon without active bit" 1 "active bit never set"
reset; echo "$HERE/fixtures/beacon_1280x720_x960x540.png" >"$T/s/screen"; check "screencap beacon" 0 "beacon (screencap): bits=0x1aa401 active=1"

((fails == 0)) && echo "all passed" || { echo "$fails failed"; exit 1; }
