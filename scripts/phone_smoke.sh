#!/usr/bin/env bash
# ForeverGo phone smoke test: pre-checks, install, launch, beacon check, screenshots. Never rotates, force-stops or
# switches the phone away from the game, and taps nothing but Play (only with --press-play); the game is left running.
#
# Usage: scripts/phone_smoke.sh SERIAL APK [--dry-run] [--press-play] [--out DIR] [--wait S] [--world-wait S] [--x-size WxH]
set -euo pipefail

PKG=app.wowforeverytouch
ACTIVITY=$PKG/app.gamenative.MainActivityAliasDefault
HERE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(cd "$HERE/.." && pwd)

die() { echo "REFUSE: $*" >&2; exit 1; }
[[ $# -ge 2 ]] || { sed -n 2,5p "$0" | sed 's/^# \{0,1\}//'; exit 2; }
SERIAL=$1 APK=$2
shift 2
DRY=false PRESS=false OUT="" WAIT=240 WORLD_WAIT=600 X_SIZE=""
POLL=${SMOKE_POLL:-5}
while [[ $# -gt 0 ]]; do
	case $1 in
		--dry-run) DRY=true ;;
		--press-play) PRESS=true ;;
		--world-wait) WORLD_WAIT=$2; shift ;;
		--out) OUT=$2; shift ;;
		--wait) WAIT=$2; shift ;;
		--x-size) X_SIZE=$2; shift ;;
		*) die "unknown option $1" ;;
	esac
	shift
done
[[ -f $APK || $DRY == true ]] || die "no APK at $APK"

# Every adb call goes through here: printed always, run only without --dry-run.
adb_() {
	echo "+ adb -s $SERIAL $*" >&2
	$DRY && return 0
	adb -s "$SERIAL" "$@"
}
shot() {
	local file=$DIR/$(date +%H%M%S)-$1.png
	LAST=$file
	echo "+ adb -s $SERIAL exec-out screencap -p > $file" >&2
	$DRY && return 0
	adb -s "$SERIAL" exec-out screencap -p >"$file"
	echo "screenshot: $file"
}
focus() { adb_ shell dumpsys window | grep -m1 'mCurrentFocus=' | tr -d '\r' || true; }
display() { adb_ shell dumpsys window displays | grep -m1 -o 'cur=[0-9]*x[0-9]*' | cut -d= -f2 || true; }
landscape() { [[ $1 =~ ^([0-9]+)x([0-9]+)$ ]] && ((BASH_REMATCH[1] > BASH_REMATCH[2])); }

# Taps Play once, only while our launcher is in front in landscape and the UI dump shows exactly one enabled Play.
# Anything else in front (permission prompt, system dialog, another app) is reported and waited on, never tapped.
pressed=false seen=""
press_play() {
	local now at
	now=$(focus)
	if [[ $now != *"$PKG/"* ]]; then
		[[ $now == "$seen" ]] || echo "not pressing Play: ${now:-nothing} is in front; waiting, never tapping it"
		seen=$now
		return 0
	fi
	landscape "$(display)" || { echo "not pressing Play: display is not landscape"; return 0; }
	echo "+ adb -s $SERIAL exec-out uiautomator dump /dev/tty | python3 $HERE/ui_find.py $PKG $ROOT/app/src/main/res" >&2
	at=$(adb -s "$SERIAL" exec-out uiautomator dump /dev/tty | python3 "$HERE/ui_find.py" "$PKG" "$ROOT/app/src/main/res") || return 0
	adb_ shell input tap $at
	pressed=true
	echo "pressed Play at $at"
}

echo "== 1. pre-checks"
state=$(adb_ get-state || true)
$DRY || [[ $state == device ]] || die "$SERIAL is not connected (state: ${state:-none})"

wake=$(adb_ shell dumpsys power | grep -m1 -o 'mWakefulness=[A-Za-z]*' || true)
$DRY || [[ $wake == mWakefulness=Awake ]] || die "screen is off ($wake)"

home=$(adb_ shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1 | cut -d/ -f1 | tr -d '\r' || true)
now=$(focus)
echo "focus: ${now:-?}  home: ${home:-?}"
if ! $DRY; then
	[[ $now == *"$PKG/"* || ( -n $home && $now == *"$home/"* ) ]] || die "another app is in front: $now"
	[[ $now == *Keyguard* || $now == *NotificationShade* ]] && die "phone is locked or the shade is down: $now"
fi

size=$(display)
echo "display: ${size:-?}"
$DRY || landscape "$size" || die "display is portrait or unreadable (${size:-?}); ForeverGo is landscape only and this script never rotates"

echo "== 2. install"
adb_ install -r "$APK"
version=$(adb_ shell dumpsys package $PKG | grep -m1 -o 'versionName=[^ ]*' | cut -d= -f2 | tr -d '\r' || true)
$DRY && version=dry-run
echo "installed versionName: ${version:-?}"

DIR=${OUT:-$(cd "$ROOT/.." && pwd)/phone-tests/$(date +%F)-${version:-unknown}}
$DRY || mkdir -p "$DIR"
echo "screenshots: $DIR"

echo "== 3. launch"
# Fresh log so "first frame" below is from this launch; BeaconReader logs it on the first X frame of the game.
adb_ logcat -c
adb_ shell am start -n "$ACTIVITY"
$DRY || sleep ${SMOKE_SETTLE:-4}
shot 01-launched
$PRESS || echo "waiting up to ${WAIT}s for the game window (BeaconReader first frame). Press Play yourself, or rerun with --press-play."
$PRESS && echo "waiting up to ${WAIT}s for the game window; pressing Play once when the launcher shows it"
first=""
for ((t = 0; t < WAIT; t += 5)); do
	$DRY && break
	first=$(adb -s "$SERIAL" logcat -d -s BeaconReader:I | grep -m1 -o 'first frame [0-9]*x[0-9]*' || true)
	[[ -n $first ]] && break
	$PRESS && ! $pressed && press_play
	sleep "$POLL"
done
if $DRY; then
	adb_ logcat -d -s BeaconReader:I
	if $PRESS; then
		focus >/dev/null
		display >/dev/null
		echo "+ adb -s $SERIAL exec-out uiautomator dump /dev/tty | python3 $HERE/ui_find.py $PKG $ROOT/app/src/main/res" >&2
		echo "+ adb -s $SERIAL shell input tap <Play centre from the dump>" >&2
	fi
fi
$DRY || [[ -n $first ]] || { shot 02-no-game-window; die "no game window after ${WAIT}s (left as it is)"; }
echo "game window: ${first:-?}"
shot 02-game-window

echo "== 4. addon beacon: polling every ${POLL}s for up to ${WORLD_WAIT}s (the addon only runs in the world)"
# The app paints a black mask over the strip on screen (WowTouchLayer.beaconMask), so the screencap usually reads
# "no beacon" during a touch session; BeaconReader's own logcat line is the fallback.
x=${X_SIZE:-${first#first frame }}
poll=$DIR/.beacon-poll.png
result="" last="" status=0 start=$SECONDS minute=0
if $DRY; then
	echo "+ adb -s $SERIAL exec-out screencap -p > $poll" >&2
	echo "+ python3 $HERE/beacon_decode.py $poll --x-size <X screen>" >&2
	adb_ logcat -d -s BeaconReader:D
fi
while ! $DRY; do
	elapsed=$((SECONDS - start))
	((elapsed / 60 > minute)) && { minute=$((elapsed / 60)); shot "03-waiting-${minute}m"; }
	adb -s "$SERIAL" exec-out screencap -p >"$poll"
	src=screencap
	if ! line=$(python3 "$HERE/beacon_decode.py" "$poll" ${x:+--x-size "$x"}); then
		src=logcat line=""
		bits=$(adb -s "$SERIAL" logcat -d -s BeaconReader:D | grep -o 'bits=[0-9a-fnul]*' | tail -1 | cut -d= -f2 || true)
		[[ $bits =~ ^[0-9a-f]+$ ]] && line=$(python3 "$HERE/beacon_decode.py" --bits "$bits")
	fi
	[[ -n $line ]] && last="$line ($src)"
	[[ $line == *" active=1 "* ]] && { result="beacon ($src): $line"; break; }
	((elapsed >= WORLD_WAIT)) && break
	sleep "$POLL"
done
rm -f "$poll"
if $DRY || [[ -n $result ]]; then
	echo "${result:-beacon: ?}"
	shot 03-in-world
elif [[ -n $last ]]; then
	echo "FAIL: addon beacon seen but the active bit never set in ${WORLD_WAIT}s: $last"
	status=1
else
	echo "FAIL: still at login/character select after ${WORLD_WAIT}s (no beacon yet)"
	status=1
fi

echo "== 5. done"
shot 04-final
echo "game left running; screenshots in $DIR"
exit $status
