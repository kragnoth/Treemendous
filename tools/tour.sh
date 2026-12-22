#!/usr/bin/env bash
# Runs the scripted tour (src/gametest/.../TourDriver) on a hidden 1920x1080 display: KWin's virtual backend in its
# own D-Bus session, so no window appears on the desktop and the real session is left alone. The game still renders
# on the GPU. Output: run/screenshots/tour_*.png and run/tour/report.md. The tour world is a fresh copy of the
# settings of run/saves/"New World (1)" (override with TOUR_TEMPLATE=<save name>).
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ "${WAYLAND_DISPLAY:-}" == treemendous-tour ]]; then   # inside the hidden display
    exec ./gradlew runTour --console=plain \
        ${TOUR_TEMPLATE:+-Ptour_template="$TOUR_TEMPLATE"}
fi
rm -f run/screenshots/tour_*.png run/tour/report.md
exec dbus-run-session -- kwin_wayland --virtual --width 1920 --height 1080 --no-lockscreen --xwayland \
    --socket treemendous-tour --exit-with-session "$PWD/tools/tour.sh"
