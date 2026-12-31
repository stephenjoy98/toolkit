#!/usr/bin/env bash
# Emulator smoke test, run by CI on a booted emulator: installs the debug APK, shares a few tracked links to
# Toolkit's "Clean link" (so history and the recap have data), taps through every screen (home in grid and list,
# Link cleaner, its settings, history, own rules, your recap, a tracker kind, community recap, Settings incl.
# light theme, About, Changelog) and saves a screenshot of each, a screen recording, the UI tree where a tap
# missed, and the logs. Then the Video splitter: a test video split at a marker and into equal parts. Exits non-zero only if the app crashed. Keep the tap labels in step with the UI text.
#
#   tools/emulator-smoke.sh <debug.apk> <version> [output dir] [suite]
#
# suite = links, app, video, music, steps, picker or all (default). CI runs links, app and video at once, each on its own emulator, so
# the whole check takes about as long as the slowest one; screenshot names don't overlap, so they share one folder.
set -uo pipefail

APK=$1
VERSION=$2
OUT=${3:-emulator-output}
SUITE=${4:-all}
PKG=io.github.stephenjoy98.toolkit
mkdir -p "$OUT"
NOTES="$OUT/steps.txt"
: > "$NOTES"

note() { echo "$*" | tee -a "$NOTES"; }

# Waits (default 2 s, or $2) for the screen to settle, then saves a screenshot. Taps already wait for what they
# tap, so this pause only covers the animation into the new screen.
shot() {
    sleep "${2:-2}"
    adb exec-out screencap -p > "$OUT/$1.png" && note "screenshot $1"
}

# The emulator itself sometimes shows "… isn't responding" (often the launcher); tap Wait so it doesn't block.
dismiss_system_dialogs() {
    adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    if adb shell cat /sdcard/ui.xml | grep -q "isn't responding\|keeps stopping"; then
        local xy
        xy=$(adb shell cat /sdcard/ui.xml | python3 -I -c "
import re, sys
for m in re.finditer(r'text=\"(Wait|Close app|OK)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]', sys.stdin.read()):
    x1, y1, x2, y2 = map(int, m.groups()[1:])
    print((x1 + x2) // 2, (y1 + y2) // 2)
    break
")
        if [ -n "$xy" ]; then
            # shellcheck disable=SC2086
            adb shell input tap $xy
            note "dismissed a system 'not responding' dialog"
            sleep 2
        fi
    fi
}

# Taps the centre of the first on-screen element whose text (mode text) or content description (mode desc)
# is exactly $2. Saves the UI tree and notes it if there's no such element.
# A slow emulator can still be drawing (or showing the launcher) at the first look, so it looks again for ~15 s.
# One UI dump per look (each takes about a second): the same tree is checked for a system "not responding" dialog.
tap() {
    local mode=$1 label=$2 xy="" try
    for try in 1 2 3 4 5 6 7 8 9 10; do
    # A failed dump would leave the previous tree behind; start from none.
    adb shell rm -f /sdcard/ui.xml
    adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
    if grep -q "isn't responding\|keeps stopping" "$OUT/.ui.xml" 2> /dev/null; then
        dismiss_system_dialogs
        continue
    fi
    xy=$(python3 -I - "$OUT/.ui.xml" "$mode" "$label" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, mode, label = sys.argv[1:4]
attr = "text" if mode == "text" else "content-desc"
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)
for node in root.iter("node"):
    if node.get(attr) == label:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
    [ -n "$xy" ] && break
    sleep 1
    done
    if [ -n "$xy" ]; then
        # shellcheck disable=SC2086
        adb shell input tap $xy
        note "tapped $mode \"$label\" at $xy"
    else
        local name
        name="missing-$(echo "$label" | tr -c 'A-Za-z0-9' '-')"
        cp "$OUT/.ui.xml" "$OUT/$name.xml" 2>/dev/null
        note "MISSING $mode \"$label\" (UI tree saved as $name.xml)"
    fi
}

back() { adb shell input keyevent KEYCODE_BACK; sleep "${1:-1}"; }

# Prints "x y" for the centre of the first element whose text is exactly $1 (nothing if there's none).
centre_of() {
    adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
    python3 -I - "$OUT/.ui.xml" "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
for node in root.iter("node"):
    if node.get("text") == sys.argv[2]:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
}

# Centre of the first element whose text starts with $1 (mode "prefix") or whose content-desc is $1 (mode "desc").
centre_match() {
    adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
    python3 -I - "$OUT/.ui.xml" "$1" "$2" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
mode, want = sys.argv[2], sys.argv[3]
for node in root.iter("node"):
    if mode == "prefix": ok = (node.get("text") or "").startswith(want)
    elif mode == "descprefix": ok = (node.get("content-desc") or "").startswith(want)
    else: ok = node.get("content-desc") == want
    if ok:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
}

# Prints "true" or "false": whether the switch on the row whose text is exactly $1 is on (the row's own checked state or
# that of a switch inside it), nothing if the row isn't on screen.
checked_of() {
    adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/.ui.xml" > /dev/null 2>&1
    python3 -I - "$OUT/.ui.xml" "$1" <<'PY'
import sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
parents = {c: p for p in root.iter() for c in p}
for node in root.iter("node"):
    if node.get("text") == sys.argv[2]:
        row = node
        while row in parents and row.get("checkable") != "true" and not any(d.get("checkable") == "true" for d in row.iter("node")):
            row = parents[row]
        hits = [row] if row.get("checkable") == "true" else [d for d in row.iter("node") if d.get("checkable") == "true"]
        if hits:
            print(hits[0].get("checked"))
        break
PY
}

# Like tap, but scrolls down (up to 5 times) until the element is on screen.
tap_scrolling() {
    local mode=$1 label=$2 attr
    [ "$mode" = text ] && attr=text || attr=content-desc
    for _ in 1 2 3 4 5; do
        adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
        if adb shell cat /sdcard/ui.xml | grep -q "$attr=\"$label\""; then
            tap "$mode" "$label"
            return
        fi
        adb shell input swipe 540 1700 540 700 300
        sleep 1
    done
    tap "$mode" "$label"
}

note "Suite $SUITE: Toolkit $VERSION on $(adb shell getprop ro.build.version.release | tr -d '\r') (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"

# -g grants the runtime permissions it asks for (notifications).
adb install -r -g "$APK" | tee -a "$NOTES"

# Every haptic played goes to the log (app-common's docs/HAPTICS.md); steps.txt lists them at the end.
adb shell setprop log.tag.Haptics VERBOSE
adb logcat -G 16M; adb logcat -c
adb shell screenrecord --time-limit 170 --bit-rate 3000000 /sdcard/run.mp4 &
REC=$!

# Shares a link to Toolkit's "Clean link" (CleanActivity), which cleans it, copies it and records it.
share() {
    adb shell "am start -W -a android.intent.action.SEND -t text/plain -n $PKG/.links.CleanActivity --es android.intent.extra.TEXT '$1'" > /dev/null
    note "shared $1"
    sleep 2
}

# Opens Toolkit and waits (up to a minute) until the home screen is really on screen.
open_home() {
    adb shell am start -W -n "$PKG/.ui.MainActivity" | tee -a "$NOTES"
    for _ in $(seq 1 20); do
        dismiss_system_dialogs
        adb shell cat /sdcard/ui.xml | grep -q 'text="Search tools"' && break
        sleep 3
    done
}

# Links: shares tracked links (so history and the recap have data), home in grid and list, the link cleaner, its
# settings pages, recap and community recap (declined).
suite_links() {
    share "https://www.amazon.ca/dp/B0C1234567?tag=someone-20&ref_=nav_signin&th=1"
    share "https://youtu.be/dQw4w9WgXcQ?si=AbCdEf123456"
    share "https://www.instagram.com/p/C1abcDEF/?igsh=MTc4MmM1YmI2Ng=="
    share "https://example.com/article?utm_source=newsletter&utm_medium=email&utm_campaign=december"
    share "https://www.nytimes.com/2026/12/01/world/story.html?smid=tw-share&fbclid=IwAR0abc"
    shot 00-share-toast 1

    open_home
    shot 01-home 4

    # Grid or list, grouped or A to Z.
    tap desc "View: grid or list"
    shot 02-view-menu 2
    tap text "List"
    shot 03-home-list 2
    tap desc "View: grid or list"
    tap text "Group by kind"
    # "Group by kind" is a checkbox, so the menu stays open: close it with back.
    back 1
    shot 04-home-a-to-z 2
    tap desc "View: grid or list"
    tap text "Group by kind"
    tap text "Grid"
    sleep 1

    # The link cleaner and its pages.
    tap text "Link cleaner"
    shot 05-link-cleaner 3
    tap text "Clean as you copy"
    shot 06-setup-dialog 2
    tap text "Not now"
    tap_scrolling text "See all"
    shot 07-history 3
    back
    tap desc "Your recap"
    shot 08-recap-week 4
    tap text "Month"
    shot 09-recap-month 3
    tap text "Year"
    shot 10-recap-year 3
    tap_scrolling text "Campaign tags"
    shot 11-recap-kind 3
    back
    tap_scrolling text "Community recap ›"
    # The first visit asks "Add your counts?"; decline so the emulator never reports to the live server.
    shot 12-community-ask 6
    tap_scrolling text "No thanks"
    shot 12b-community 4
    back
    back
    tap desc "Link cleaner settings"
    shot 13-link-settings 3
    # Its five short pages (0.8.0).
    tap text "What gets removed"
    shot 13a-what-gets-removed 2
    tap text "Remove every parameter"
    shot 13b-remove-every-parameter-on 2
    tap text "Remove every parameter"
    back
    tap text "History and recap"
    shot 13d-history-and-recap 2
    # Opens the opt-in sheet and declines: the emulator must never send a report to the real server.
    tap_scrolling text "Add to the community recap"
    shot 13c-community-opt-in 2
    tap_scrolling text "No thanks"
    tap_scrolling text "Keep links"
    shot 14-keep-links 2
    tap text "Last 50 links"
    sleep 1
    back
    tap text "Change links"
    shot 14b-change-links 2
    back
    tap text "Rules"
    shot 14c-rules 2
    tap text "Your own rules"
    shot 15-own-rules 3
    back
    back
    tap text "When a link is cleaned"
    shot 16-when-cleaned 2
    back
    back
    back

}

# The rest of the app: Settings, the light theme, About, clean as you copy, winter and What's new.
suite_app() {
    open_home
    # Settings, the light theme, About and the changelog.
    tap desc "Settings"
    shot 17-settings 3
    tap text "Look and feel"
    shot 17b-look 2
    tap text "Light"
    shot 18-look-light 3
    back
    shot 18b-settings-light 2
    back
    shot 19-home-light 3
    tap desc "Settings"
    tap text "Look and feel"
    tap text "Dark"
    sleep 1
    back
    # 1.2.0 Settings › Permissions (app-common's layout): what Toolkit may do, before anything is allowed.
    tap_scrolling text "Permissions"
    shot 21b-permissions 3
    back
    tap_scrolling text "About Toolkit"
    shot 20-about 4
    adb shell input swipe 540 1700 540 400 300
    shot 21-about-bottom 3
    back
    back

    # Clean as you copy, end to end: switch the accessibility service on, go to the home screen, put a tracked link on
    # the clipboard as another app would (debug-only DebugCopyReceiver), and check the service cleaned it from its
    # 1x1 focus window (no CleanActivity). The logcat lines tell which path ran.
    adb shell settings put secure enabled_accessibility_services "$PKG/$PKG.links.CopyWatcherService"
    adb shell settings put secure accessibility_enabled 1
    sleep 4
    adb shell input keyevent KEYCODE_HOME
    sleep 2
    adb logcat -G 16M; adb logcat -c
    adb shell am broadcast -n "$PKG/.links.DebugCopyReceiver" --es text "'https://www.youtube.com/watch?v=dQw4w9WgXcQ&si=CopyTest123&feature=share'" > /dev/null
    shot 22-copy-watcher-toast 1
    sleep 2
    adb logcat -d | grep -E "CopyWatcher|Denying clipboard|CleanActivity" | sed 's/^/logcat: /' | tee -a "$NOTES"
    if adb logcat -d | grep -q "Read the clipboard from the focus window: Cleaned"; then
        note "copy watcher: cleaned from the focus window"
    else
        note "COPY WATCHER: the focus window didn't clean the link (see the logcat lines above)"
    fi
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    tap text "Link cleaner"
    shot 23-after-copy 3
    back
    # Permissions again: Accessibility is allowed now; switched off, it reads "Turned off" (allowed once, taken back).
    tap desc "Settings"
    tap_scrolling text "Permissions"
    shot 23b-permissions-allowed 3
    adb shell settings delete secure enabled_accessibility_services > /dev/null  # (put with "" loses the quotes over adb)
    adb shell input keyevent KEYCODE_HOME; sleep 1
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    shot 23c-permissions-turned-off 3
    centre_of "Turned off" | grep -q . && note "permissions: accessibility reads Turned off" || note "MISSING Turned off on the Permissions page"
    back
    back

    # 1.x (2026-12-22): the winter switch, then What's new after an update (short, then all the notes). Pretends the
    # last version seen was 0.5.0 and opens the app again.
    adb shell am force-stop "$PKG"; sleep 1
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    sleep 3
    shot 90-home-dock 2
    tap desc "Settings"
    tap text "Look and feel"
    tap_scrolling text "Winter"
    shot 91-winter-switched 2
    tap_scrolling text "Winter"
    shot 92-winter-back 2
    adb shell am force-stop "$PKG"; sleep 1
    adb shell "run-as $PKG sed -i 's|name=\"last_seen_version\">[^<]*<|name=\"last_seen_version\">0.5.0<|' shared_prefs/toolkit.xml"
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    shot 93-whats-new-short 6
    tap text "All the notes"
    shot 94-whats-new-all 3
    tap text "Got it"
    shot 95-after-whats-new 2

    # 1.4.2 (app-common eb9a4e0): a page that's leaving takes no touches. Before, for about half a second after Back, a
    # tap landed on the invisible page just left and could flip a switch there. With animations 5x slower, press Back on
    # Look and feel and tap where "Colours from wallpaper" was 0.3 s later, in one adb call; the switch mustn't change.
    # Snow off first, or uiautomator can't read the page while it moves.
    tap desc "Settings"
    tap text "Look and feel"
    [ "$(checked_of "Winter")" = true ] && tap_scrolling text "Winter" && sleep 1
    xy=$(centre_of "Colours from wallpaper")
    before=$(checked_of "Colours from wallpaper")
    if [ -n "$xy" ] && [ -n "$before" ]; then
        adb shell settings put global animator_duration_scale 5
        sleep 1
        adb shell "input keyevent KEYCODE_BACK; sleep 0.3; input tap $xy"
        sleep 4
        shot 96-tap-after-back 1
        adb shell settings put global animator_duration_scale 1
        adb shell am force-stop "$PKG"; sleep 1
        adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
        sleep 2
        tap desc "Settings"
        tap text "Look and feel"
        after=$(checked_of "Colours from wallpaper")
        shot 97-look-after-tap 1
        if [ "$after" = "$before" ]; then note "tap after back: Colours from wallpaper stayed $before"
        else note "MISSING: a tap after Back changed Colours from wallpaper ($before -> $after)"; fi
    else
        note "MISSING: Colours from wallpaper on Look and feel (xy='$xy' checked='$before')"
    fi
    back
    back

    # 1.5.0 Settings › Localization (app-common): change the date format, check a date shown elsewhere follows, then put it back.
    page localization
    shot 98-localization 2
    tap text "Date format"
    shot 98b-date-formats 2
    tap text "31 January, 2028"
    sleep 1
    centre_of "31 January, 2028" | grep -q . && note "localization: Date format reads 31 January, 2028" || note "MISSING the new date format on the Localization page"
    adb shell am start -W -n "$PKG/.ui.MainActivity" --es open settings > /dev/null; sleep 2
    shot 99-settings-dates-changed 2
    centre_of "Dates as 31 January, 2028" | grep -q . && note "localization: Settings reads Dates as 31 January, 2028" || note "MISSING Dates as 31 January, 2028 in Settings"
    page localization
    tap text "Date format"
    tap text "2028-01-31"
    sleep 1
    back

}

suite_video() {
    # 0.10.0 Video splitter: a 20-second test video (tools/smoke-video.mp4, keyframes every 2 s) is put in the app's own
    # files and shared to Toolkit as a file:// URI ("Split video" in the Share menu takes a content URI from real apps;
    # the shell can't grant one, and every part of the splitter reads file URIs the same way). It's split twice: at a
    # marker with exact cuts (Media3 Transformer), then into equal parts with exact cuts off (MediaMuxer copy).
    VIDEO="$(dirname "$0")/smoke-video.mp4"
    adb push "$VIDEO" /data/local/tmp/smoke-test.mp4 > /dev/null
    adb shell chmod 644 /data/local/tmp/smoke-test.mp4
    # The app's files folder doesn't exist until it first runs, and this suite starts on a fresh install.
    adb shell "run-as $PKG mkdir -p files"
    adb shell "run-as $PKG cp /data/local/tmp/smoke-test.mp4 files/smoke-test.mp4"
    adb shell "run-as $PKG ls -l files/smoke-test.mp4" > /dev/null 2>&1 || note "MISSING the test video in the app's files"
    share_video() {
        adb shell "am start -W -a android.intent.action.SEND -t video/mp4 -n $PKG/.ui.MainActivity --eu android.intent.extra.STREAM file:///data/data/$PKG/files/smoke-test.mp4" > /dev/null
        note "shared the test video"
    }
    adb shell am force-stop "$PKG"; sleep 1
    adb shell rm -rf /sdcard/Movies/VideoSplits
    share_video
    shot 30-video-markers 6
    tap desc "Timeline"
    tap text "Add marker"
    shot 31-video-marker-added 2
    tap desc "Timeline"
    shot 32-video-marker-selected 2
    # Dragging the picked marker away and back: a click when it's picked up and let go, ticks on the way.
    read -r tx ty <<< "$(centre_match desc Timeline)"
    if [ -n "${tx:-}" ]; then
        adb shell input swipe "$tx" "$ty" "$((tx + 250))" "$ty" 1200; sleep 1
        adb shell input swipe "$((tx + 250))" "$ty" "$tx" "$ty" 1200; sleep 1
        note "dragged the marker"
    else
        note "MISSING the timeline"
    fi
    tap desc "Forward 1 second"
    tap desc "Forward 1 second"
    shot 33-video-marker-moved 2
    # 33b: typing a time keeps the box and Remove/Done above the keyboard (0.11.1).
    adb shell settings put secure show_ime_with_hard_keyboard 1   # the emulator has a hardware keyboard; show the soft one
    tap text "Time"
    shot 33b-video-time-keyboard 3
    adb shell dumpsys input_method | grep -q "mInputShown=true" && note "keyboard: shown" || note "keyboard: not shown"
    back
    tap_scrolling text "Done"
    tap_scrolling text "Parts"
    shot 34-video-parts-sheet 3
    back
    tap text "Split into 2 parts"
    shot 35-video-saving 2
    for _ in $(seq 1 40); do
        adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
        adb shell cat /sdcard/ui.xml | grep -q 'parts saved\|Couldn.t finish' && break
        sleep 3
    done
    shot 36-video-done 2
    note "Movies/VideoSplits after the exact split: $(adb shell ls -l /sdcard/Movies/VideoSplits 2>&1 | tr '\n' ';')"
    tap text "Split another video"
    shot 37-video-pick 3
    share_video
    sleep 4
    tap text "Equal parts"
    tap text "10 s"
    shot 38-video-equal 3
    tap_scrolling text "Parts"
    tap_scrolling text "Exact cuts"
    shot 39-video-sheet-fast 2
    tap_scrolling text "Split into 2 parts"
    for _ in $(seq 1 30); do
        adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
        adb shell cat /sdcard/ui.xml | grep -q 'parts saved\|Couldn.t finish' && break
        sleep 2
    done
    shot 40-video-done-fast 2
    note "Movies/VideoSplits after the fast split: $(adb shell ls -l /sdcard/Movies/VideoSplits 2>&1 | tr '\n' ';')"
    adb logcat -d | grep -iE "Transformer|MediaMuxer|SplitWorker|video-split" | tail -20 | sed 's/^/logcat: /' >> "$NOTES"

    # Share all and delete (0.11.0). Backing out of the share sheet schedules nothing. Picking an app is acted out by
    # sending the share sheet's callback with adb root (the receiver isn't exported): the rows count down and a card
    # offers Keep them. Then a real delete: the debug build takes delay_ms, so the parts go 20 s later.
    shot 40b-video-share-delete 1
    tap text "Share all and delete"
    shot 40c-video-share-sheet 3
    back 2
    adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb shell cat /sdcard/ui.xml | grep -q "Deletes in" && note "MISSING nothing scheduled after backing out (rows say Deletes in)"
    adb root > /dev/null 2>&1; sleep 3; adb wait-for-device
    tap text "Share all and delete"
    sleep 3
    adb shell am broadcast -n "$PKG/.video.ChosenReceiver" 2>&1 | tail -1 | sed 's/^/picked an app: /' >> "$NOTES"
    back 2
    shot 40d-video-shared 1
    adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb shell cat /sdcard/ui.xml | grep -q "Deletes in 1 day" || note "MISSING rows saying Deletes in 1 day"
    tap text "Keep them"
    shot 40e-video-kept 2
    adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb shell cat /sdcard/ui.xml | grep -q "Deletes in" && note "MISSING Keep them (rows still count down)"
    tap text "Share all and delete"
    sleep 3
    adb shell am broadcast -n "$PKG/.video.ChosenReceiver" --el delay_ms 20000 2>&1 | tail -1 | sed 's/^/picked an app (20 s): /' >> "$NOTES"
    back 2
    shot 40f-video-deleting-soon 1
    before=$(adb shell ls /sdcard/Movies/VideoSplits 2>/dev/null | wc -l)
    for _ in $(seq 1 30); do sleep 3; adb logcat -d -s ShareCleanup | grep -q "deleted" && break; done
    after=$(adb shell ls /sdcard/Movies/VideoSplits 2>/dev/null | wc -l)
    note "Movies/VideoSplits files before the delete: $before, after: $after"
    adb logcat -d -s ShareCleanup | tail -6 | sed 's/^/logcat: /' >> "$NOTES"
    adb logcat -d -s ShareCleanup | grep -q "deleted [1-9]" || note "MISSING the shared parts being deleted"
    shot 40g-video-deleted 2

    # By size (0.11.0): the 405 KB test video in parts under 0.15 MB, fast cuts (still off from above), so they land on
    # keyframes. steps.txt lists each part's size; any over 150000 bytes is MISSING.
    tap text "Split another video"
    share_video
    sleep 4
    tap text "By size"
    tap desc "Size of each part"
    for _ in 1 2 3 4 5 6; do adb shell input keyevent KEYCODE_MOVE_END KEYCODE_DEL; done
    adb shell input text "0.15"
    adb shell input keyevent KEYCODE_ENTER
    shot 40h-video-by-size 3
    adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    note "by size: $(adb shell cat /sdcard/ui.xml | grep -o 'text="[^"]*each under[^"]*"\|text="[^"]*already under[^"]*"\|text="Measuring[^"]*"' | head -1)"
    adb logcat -d -s SizePlan | tail -2 | sed 's/^/logcat: /' >> "$NOTES"
    adb shell rm -rf /sdcard/Movies/VideoSplits
    tap_scrolling text "$(adb shell cat /sdcard/ui.xml | grep -o 'Split into [0-9]* parts' | head -1)"
    for _ in $(seq 1 30); do
        adb shell rm -f /sdcard/ui.xml; rm -f "$OUT/.ui.xml"; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
        adb shell cat /sdcard/ui.xml | grep -q 'parts saved\|Couldn.t finish' && break
        sleep 2
    done
    shot 40i-video-done-by-size 2
    sizes=$(adb shell "stat -c '%s %n' /sdcard/Movies/VideoSplits/*" 2>&1 | tr '\n' ';')
    note "by size, parts: $sizes"
    echo "$sizes" | tr ';' '\n' | awk '$1+0 > 150000 { bad = 1 } END { exit !bad }' && note "MISSING every part under 0.15 MB"

    tap text "Split another video"
    tap desc "Video splitter settings"
    shot 41-video-settings 3
    adb shell input swipe 540 1700 540 700 300
    tap text "5 min"
    shot 41b-video-settings-after-sharing 2
    tap text "Save parts to"
    shot 42-video-folder-dialog 2
    tap text "Cancel"
    tap text "Part names"
    shot 43-video-names-dialog 2
    tap text "Cancel"
    back
    back
    shot 44-home-video 3
}

suite_music() {
    # 1.1.0 Music widget. The emulator has no YouTube Music, so a debug-only receiver plays a pretend song in a media
    # session of Toolkit's own, and the widget is switched to "Any app" to follow it. Notification access is granted
    # with `cmd notification allow_listener`, as the person would in Android's settings.
    LISTENER="$PKG/io.github.stephenjoy98.toolkit.music.MusicListener"
    adb shell am force-stop "$PKG"; sleep 1
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    sleep 3
    # 1.3.0: the home tile is "Widgets" (its filter chip has the same name), so open the page directly.
    page widgets
    shot 59-widgets 3
    tap text "YouTube Music"
    shot 60-music-no-access 3
    adb shell cmd notification allow_listener "$LISTENER"
    sleep 3
    adb shell am broadcast -n "$PKG/.music.DebugMediaReceiver" --es do play > /dev/null
    sleep 2
    back; tap text "YouTube Music"
    tap_scrolling text "Any app"
    shot 61-music-playing 4
    adb logcat -d -s MusicSession | tail -1 | sed 's/^/logcat: /' >> "$NOTES"
    tap desc "Pause"
    # A slow emulator can take a while to pass the tap on.
    for _ in 1 2 3 4 5; do sleep 2; adb logcat -d -s DebugMedia | grep -q "paused" && break; done
    adb logcat -d -s DebugMedia | grep -q "paused" && note "widget pause: reached the player" || note "MISSING widget pause in the player's log"
    shot 62-music-paused 2
    tap desc "Next"
    sleep 1
    adb logcat -d -s DebugMedia | grep -q "next pressed" && note "widget next: reached the player" || note "MISSING widget next in the player's log"
    # 1.3.0: repeat in place of dislike (the pretend player is a MediaSessionCompat, which has a repeat mode).
    tap desc "Repeat off"
    sleep 2
    adb logcat -d -s DebugMedia | grep -q "repeat 2" && note "widget repeat: all reached the player" || note "MISSING widget repeat all in the player's log"
    shot 62b-music-repeat-all 2
    tap desc "Repeat all"
    sleep 2
    adb logcat -d -s DebugMedia | grep -q "repeat 1" && note "widget repeat: one reached the player" || note "MISSING widget repeat one in the player's log"
    shot 62c-music-repeat-one 2
    tap desc "Play"
    # Put the widget on the home screen: Android asks, the launcher's dialog has an Add button.
    tap_scrolling text "Add to home screen"
    sleep 3
    shot 63-music-pin-dialog 1
    for label in "Add" "ADD" "Add automatically" "ADD AUTOMATICALLY"; do
        xy=$(centre_of "$label"); [ -n "$xy" ] && { adb shell input tap $xy; note "pin dialog: tapped $label"; sleep 2; }
    done
    adb shell input keyevent KEYCODE_HOME
    shot 64-music-home 4
    adb shell dumpsys appwidget | grep -c "MusicWidget" | sed 's/^/appwidget entries: /' >> "$NOTES"
    adb shell am broadcast -n "$PKG/.music.DebugMediaReceiver" --es do stop > /dev/null
    sleep 3
    shot 65-music-home-nothing 2
    adb shell am start -W -n "$PKG/.ui.MainActivity" > /dev/null
    shot 66-music-nothing-page 3
    back
}

# Opens one of Toolkit's pages the way a notification or widget does (MainActivity's EXTRA_OPEN).
page() { adb shell am start -W -n "$PKG/.ui.MainActivity" --es open "$1" > /dev/null; sleep 2; }

suite_steps() {
    # 1.3.0 Step counter widget. The page first shows example numbers (nothing allowed), then a third metric is turned
    # on and its colour sheet opened. Health Connect's read permissions are granted with pm grant (Android 14 keeps them
    # as runtime permissions), the page reads again (the emulator has no step data: "No data yet"), and the widget is
    # put on the home screen.
    adb shell am force-stop "$PKG"; sleep 1
    page widgets
    shot 70-widgets 3
    tap text "Step counter"
    shot 71-steps-setup 3
    tap_scrolling text "Calories burned"
    shot 72-steps-three 2
    tap_scrolling text "Floors climbed"
    shot 73-steps-up-to-three 1
    xy=$(centre_match prefix "Up to 3"); [ -n "$xy" ] && note "steps: fourth refused (Up to 3)" || note "MISSING the Up to 3 message"
    adb shell input swipe 540 600 540 1700 300; sleep 1
    adb shell input swipe 540 600 540 1700 300; sleep 1
    shot 74-steps-preview-three 2
    for p in READ_STEPS READ_DISTANCE READ_ACTIVE_CALORIES_BURNED READ_FLOORS_CLIMBED READ_EXERCISE READ_HEALTH_DATA_IN_BACKGROUND; do
        adb shell pm grant "$PKG" "android.permission.health.$p" 2>&1 | sed "s/^/grant $p: /" >> "$NOTES"
    done
    adb shell am force-stop "$PKG"; sleep 1
    page steps
    shot 75-steps-allowed 4
    adb logcat -d -s HealthData | tail -3 | sed 's/^/logcat: /' >> "$NOTES"
    tap_scrolling text "Add to home screen"
    sleep 3
    for label in "Add" "ADD" "Add automatically" "ADD AUTOMATICALLY"; do
        xy=$(centre_of "$label"); [ -n "$xy" ] && { adb shell input tap $xy; note "pin dialog: tapped $label"; sleep 2; }
    done
    adb shell input keyevent KEYCODE_HOME
    shot 76-steps-home 4
    adb shell dumpsys appwidget | grep -c "StepWidget" | sed 's/^/step widget entries: /' >> "$NOTES"
    page permissions
    shot 77-permissions-health 3
    back
}

# 1.6.0 Picture picker (owner-approved mockup 2026-12-31): Toolkit serves other apps that ask for a picture. Off by default, so
# first check Android doesn't list it; switch it on in Settings › Picture picker; then the debug-only DebugPickCaller stands in for
# another app (GET_CONTENT image/*). The emulator has no photos, so the crop step gets tools/smoke-picture.jpg (1600x1200, with a
# made-up GPS position in its EXIF) through the debug-only debug_picture extra; the result must have no EXIF.
handlers() {
    for action in GET_CONTENT PICK; do
        note "who answers $action image/* ($1): $(adb shell cmd package query-activities --brief -a android.intent.action.$action -t 'image/*' 2>/dev/null | tr -d '\r' | grep '/' | tr -s ' \n' ' ')"
    done
}
suite_picker() {
    open_home
    handlers "switch off"
    adb shell cmd package query-activities --brief -a android.intent.action.GET_CONTENT -t 'image/*' | grep -q "$PKG/" \
        && note "MISSING: Toolkit is offered while the switch is off" || note "picker: not offered while off"
    page picker
    shot 100-picker-settings 2
    [ "$(checked_of "Let other apps use it")" = false ] && note "picker: switch starts off" || note "MISSING the switch off at first"
    tap text "Let other apps use it"
    sleep 1
    shot 101-picker-on 1
    [ "$(checked_of "Let other apps use it")" = true ] && note "picker: switched on" || note "MISSING the switch turning on"
    handlers "switch on"
    adb shell cmd package query-activities --brief -a android.intent.action.GET_CONTENT -t 'image/*' | grep -q "$PKG/" \
        && note "picker: offered for GET_CONTENT once on" || note "MISSING: Toolkit isn't offered once on"

    # Where is it? The sources sheet, then Android's photo picker from it, then back out: the asking app gets nothing.
    adb logcat -c
    adb shell am start -W -n "$PKG/.picker.DebugPickCaller" > /dev/null
    shot 102-picker-sources 3
    for row in "Take a photo" "Find on Google Images" "Choose from gallery"; do
        centre_of "$row" | grep -q . && note "picker: source '$row' shown" || note "picker: source '$row' not shown (no such app on this emulator?)"
    done
    tap text "Choose from gallery"
    shot 103-picker-gallery 4
    back 2
    shot 103b-picker-back-to-sources 1
    back 2
    shot 103c-picker-cancelled 1
    adb logcat -d -s DebugPickCaller | grep -q "result: cancelled" && note "picker: back answers cancelled" || note "MISSING the cancelled result"

    # Fit the test picture and send it.
    adb push "$(dirname "$0")/smoke-picture.jpg" /data/local/tmp/smoke-picture.jpg > /dev/null
    adb shell chmod 644 /data/local/tmp/smoke-picture.jpg
    adb shell "run-as $PKG mkdir -p files"
    adb shell "run-as $PKG cp /data/local/tmp/smoke-picture.jpg files/smoke-picture.jpg"
    adb logcat -c
    adb shell am start -W -n "$PKG/.picker.DebugPickCaller" --es debug_picture smoke-picture.jpg > /dev/null
    shot 104-picker-crop 3
    tap text "Send it"
    shot 105-picker-result 3
    got=$(adb logcat -d -s DebugPickCaller | grep -o "result: .*" | tail -1 | tr -d '\r')
    note "picker: $got"
    echo "$got" | grep -q "1200x1200 image/jpeg" && note "picker: square, never enlarged (1200x1200 from 1600x1200)" || note "MISSING the 1200x1200 square result"

    # The person picks the frame (app-common's frame choice): 16:9 and 3:4 of the 1600x1200 test picture, longest side 1440.
    for pick in "16:9 1440x810" "3:4 900x1200"; do
        set -- $pick
        adb logcat -c
        adb shell am start -W -n "$PKG/.picker.DebugPickCaller" --es debug_picture smoke-picture.jpg > /dev/null
        sleep 2
        tap text "$1"
        shot "104-picker-frame-${1/:/x}" 2
        centre_of "Send it" | grep -q . && note "picker: Send it on screen with $1" || note "MISSING Send it on screen with $1"
        tap text "Send it"
        sleep 3
        got=$(adb logcat -d -s DebugPickCaller | grep -o "result: .*" | tail -1 | tr -d '\r')
        note "picker ($1): $got"
        echo "$got" | grep -q "$2 image/jpeg" && note "picker: $1 came back $2" || note "MISSING the $2 result for $1"
    done

    # Real sources end to end. The cleanup job: WorkManager's jobs show in jobscheduler as Toolkit's SystemJobService.
    # Read from WorkManager's own database (copied out with run-as): one waiting PickedCleanupWorker per picture sent, ~61 min.
    rm -rf "$OUT/.wm"; mkdir -p "$OUT/.wm"
    for f in androidx.work.workdb androidx.work.workdb-wal androidx.work.workdb-shm; do
        adb shell "run-as $PKG cat no_backup/$f" > "$OUT/.wm/$f" 2>/dev/null
    done
    note "picker: $(python3 -I - "$OUT/.wm/androidx.work.workdb" <<'PY'
import sqlite3, sys
try:
    rows = sqlite3.connect(sys.argv[1]).execute(
        "SELECT state, initial_delay FROM WorkSpec WHERE worker_class_name LIKE '%PickedCleanupWorker'").fetchall()
except Exception as e:
    print("cleanup jobs: can't read WorkManager's database:", e); sys.exit()
waiting = [d for s, d in rows if s == 0]
print(f"cleanup jobs waiting: {len(waiting)} of {len(rows)}, delays {sorted(set(d // 60000 for d in waiting))} min")
PY
)"
    rm -rf "$OUT/.wm"

    # Choose from gallery: the test photo in the media store, picked in Android's photo picker.
    adb push "$(dirname "$0")/smoke-picture.jpg" /sdcard/Pictures/smoke-picture.jpg > /dev/null
    adb shell content call --uri content://media/ --method scan_volume --arg external_primary > /dev/null 2>&1
    adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/smoke-picture.jpg > /dev/null 2>&1
    sleep 3
    adb logcat -c
    adb shell am start -W -n "$PKG/.picker.DebugPickCaller" > /dev/null
    sleep 2
    tap text "Choose from gallery"
    sleep 4
    xy=$(centre_match descprefix "Photo")
    if [ -n "$xy" ]; then
        # shellcheck disable=SC2086
        adb shell input tap $xy; note "picker: tapped the test photo in the photo picker at $xy"
        shot 107-picker-gallery-crop 4
        tap text "Send it"
        sleep 3
        got=$(adb logcat -d -s DebugPickCaller | grep -o "result: .*" | tail -1 | tr -d '\r')
        note "picker (gallery): $got"
        echo "$got" | grep -q "1200x1200 image/jpeg" && note "picker: gallery picture came back 1200x1200" || note "MISSING the 1200x1200 result from the gallery"
    else
        cp "$OUT/.ui.xml" "$OUT/missing-gallery-photo.xml" 2>/dev/null
        shot 107-picker-gallery-empty 1
        note "MISSING the test photo in the photo picker (UI tree saved as missing-gallery-photo.xml)"
        back 2; back 2
    fi

    # Find on Google Images (1.7.0, app-common's ImageSearchPage), against tools/fake_image_search.py on the host, never Google:
    # the empty page with the keyboard (System = light on this emulator, then dark), a search, press and hold the picture, fit it, send it.
    python3 -I "$(dirname "$0")/fake_image_search.py" 8093 > "$OUT/.fake-search.txt" 2>&1 &
    FAKE_SEARCH=$!
    sleep 1
    search_api="http://10.0.2.2:8093/images?q="
    open_search() {
        adb logcat -c
        adb shell am force-stop "$PKG"; sleep 1
        adb shell am start -W -n "$PKG/.picker.DebugPickCaller" --es image_search "$search_api" > /dev/null
        sleep 2
        tap text "Find on Google Images"
        sleep 3
    }
    open_search
    shot 110-picker-search-empty-light 1
    centre_of "Search Google Images" | grep -q . && note "picker: search page opens empty" || note "MISSING the empty search page"
    for _ in 1 2 3 4 5; do adb shell dumpsys input_method | grep -q "mInputShown=true" && break; sleep 1; done
    adb shell dumpsys input_method | grep -q "mInputShown=true" && note "picker: keyboard up on the search page" || note "MISSING the keyboard on the empty search page"
    shot 110b-picker-search-keyboard-light 1
    # Dark theme, the same page.
    adb shell am force-stop "$PKG"; sleep 1
    page look
    tap text "Dark"
    sleep 1
    open_search
    shot 111-picker-search-empty-dark 1
    # Type only once the keyboard is up (the page asks for it itself); else the words go nowhere.
    for _ in 1 2 3 4 5; do adb shell dumpsys input_method | grep -q "mInputShown=true" && break; sleep 1; done
    adb shell dumpsys input_method | grep -q "mInputShown=true" && note "picker: keyboard up (dark)" || { note "picker: keyboard not up by itself (dark); tapping the bar"; tap text "Search for a picture"; sleep 2; }
    adb shell input text "sunset"
    sleep 1
    adb shell input keyevent KEYCODE_ENTER
    shot 112-picker-search-results 5
    grep -q "GET /images?q=sunset" "$OUT/.fake-search.txt" && note "picker: searched the stand-in for 'sunset'" || note "MISSING the search reaching the stand-in"
    # Press and hold the picture (the stand-in's page shows it full width, about y 590-1300 on the 1080x2400 emulator).
    adb shell input swipe 540 950 540 950 1500
    shot 113-picker-search-crop 4
    if centre_of "Send it" | grep -q .; then
        tap text "Send it"; sleep 3
        got=$(adb logcat -d -s DebugPickCaller | grep -o "result: .*" | tail -1 | tr -d '\r')
        note "picker (Google Images stand-in): $got"
        # Web pictures are read at most 1440 px on the long side (app-common's download), so 1600x1200 becomes 1440x1080: square 1080.
        echo "$got" | grep -q "1080x1080 image/jpeg" && note "picker: picture from the search came back 1080x1080" || note "MISSING the 1080x1080 result from the search"
    else
        note "MISSING the crop sheet after pressing and holding the picture"
    fi
    sed 's/^/stand-in: /' "$OUT/.fake-search.txt" >> "$OUT/steps.txt"
    kill "$FAKE_SEARCH" 2> /dev/null
    rm -f "$OUT/.fake-search.txt"
    # Back to the phone's theme for the rest.
    adb shell am force-stop "$PKG"; sleep 1
    page look
    tap text "System"
    sleep 1

    # Take a photo with the emulator's camera app (its virtual scene). Best effort: camera apps differ, so a miss is noted,
    # not counted as a failure.
    adb logcat -c
    adb shell am force-stop "$PKG"; sleep 1
    adb shell am start -W -n "$PKG/.picker.DebugPickCaller" > /dev/null
    sleep 2
    tap text "Take a photo"
    shot 108a-picker-camera-opened 5
    for answer in "While using the app" "Only this time" "Allow" "NEXT" "Next" "GOT IT" "Got it"; do
        xy=$(centre_of "$answer"); [ -n "$xy" ] && { adb shell input tap $xy; note "picker: camera prompt '$answer'"; sleep 2; }
    done
    shot 108-picker-camera 2
    xy=$(centre_match desc "Shutter"); [ -z "$xy" ] && xy=$(centre_match descprefix "Take photo"); [ -z "$xy" ] && xy=$(centre_match descprefix "Capture")
    if [ -n "$xy" ]; then
        adb shell input tap $xy; note "picker: camera shutter at $xy"; sleep 4
        shot 108b-picker-camera-review 1
        xy=$(centre_match desc "Done"); [ -z "$xy" ] && xy=$(centre_of "OK"); [ -z "$xy" ] && xy=$(centre_match descprefix "Accept")
        [ -n "$xy" ] && { adb shell input tap $xy; note "picker: camera Done at $xy"; sleep 4; }
        if centre_of "Send it" | grep -q .; then
            shot 108c-picker-camera-crop 1
            tap text "Send it"; sleep 3
            got=$(adb logcat -d -s DebugPickCaller | grep -o "result: .*" | tail -1 | tr -d '\r')
            note "picker (camera): $got"
            echo "$got" | grep -q "image/jpeg" && note "picker: camera photo came back" || note "picker: camera photo did not come back (not counted)"
        else
            note "picker: camera: no crop sheet after the shutter (not counted)"
        fi
    else
        cp "$OUT/.ui.xml" "$OUT/camera-tree.xml" 2>/dev/null
        note "picker: camera: no shutter found (tree in camera-tree.xml; not counted)"
    fi
    # On the CI emulator (no camera set up) Android's camera app crashes as it opens, and Android then closes the activity
    # that started it too, so the asking app gets "cancelled". Keep the few lines that show it.
    adb logcat -d | grep "FATAL EXCEPTION\|Process: \|Force finishing\|No rear-facing camera\|DebugPickCaller" | cut -c1-200 | tail -8 | sed 's/^/camera log: /' >> "$OUT/steps.txt"
    adb shell am force-stop "$PKG"; sleep 1

    # An app that asks for 16:9 at 640 px wide (aspectX/aspectY/outputX, as some apps send).
    adb logcat -c
    adb shell am start -W -n "$PKG/.picker.DebugPickCaller" --es debug_picture smoke-picture.jpg --ei aspectX 16 --ei aspectY 9 --ei outputX 640 > /dev/null
    shot 106-picker-crop-16-9 3
    tap text "Send it"
    sleep 3
    got=$(adb logcat -d -s DebugPickCaller | grep -o "result: .*" | tail -1 | tr -d '\r')
    note "picker: $got"
    echo "$got" | grep -q "640x360 image/jpeg" && note "picker: 16:9 at 640 px as asked" || note "MISSING the 640x360 result"

    # The handed-over file carries no EXIF (the test picture had a GPS position).
    newest=$(adb shell "run-as $PKG ls -t cache/picked" | tr -d '\r' | grep '^picture-' | head -1)
    adb shell "run-as $PKG cat cache/picked/$newest" > "$OUT/.picked.jpg"
    if python3 -I -c "import sys; d=open(sys.argv[1],'rb').read(); sys.exit(0 if d[:2]==b'\xff\xd8' and b'Exif' not in d else 1)" "$OUT/.picked.jpg"; then
        note "picker: result has no EXIF (location and camera left out)"
    else
        note "MISSING: the result still has EXIF, or isn't a JPEG"
    fi
    rm -f "$OUT/.picked.jpg"

    # Off again: Android stops listing Toolkit. (The debug caller shares Toolkit's task, so stop it first, or it comes back on top.)
    adb shell am force-stop "$PKG"; sleep 1
    page picker
    tap text "Let other apps use it"
    sleep 1
    adb shell cmd package query-activities --brief -a android.intent.action.GET_CONTENT -t 'image/*' | grep -q "$PKG/" \
        && note "MISSING: still offered after switching off" || note "picker: not offered once off again"
}

case "$SUITE" in
    links) suite_links ;;
    app) suite_app ;;
    video) suite_video ;;
    music) suite_music ;;
    steps) suite_steps ;;
    picker) suite_picker ;;
    all) suite_links; suite_app; suite_video; suite_music; suite_steps; suite_picker ;;
    *) note "Unknown suite: $SUITE"; exit 2 ;;
esac

kill "$REC" 2> /dev/null
sleep 3
adb pull /sdcard/run.mp4 "$OUT/run.mp4" > /dev/null 2>&1 || note "no screen recording"

adb logcat -d > "$OUT/logcat.txt"
note "haptics played: $(grep -o 'Haptics *: .*' "$OUT/logcat.txt" | sed 's/.*: //' | tr -d '\r' | sort | uniq -c | awk '{printf "%s x%s, ", $2, $1}')"
case "$SUITE" in
    video | all) for kind in GRAB STEP DROP; do grep -q "Haptics *: $kind" "$OUT/logcat.txt" || note "MISSING haptic $kind (the video timeline)"; done ;;
esac
adb logcat -d -b crash > "$OUT/crash.txt"
rm -f "$OUT/.ui.xml"

if grep -q "Process: $PKG" "$OUT/crash.txt"; then
    note "CRASH: see crash.txt"
    exit 1
fi
if ! adb shell pidof "$PKG" > /dev/null; then
    note "The app isn't running at the end of the test"
    exit 1
fi
note "No crashes"
