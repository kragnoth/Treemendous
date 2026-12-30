#!/usr/bin/env bash
# Runs the scripted tour (src/gametest/.../TourDriver) on a hidden 1920x1080 display: KWin's virtual backend in its
# own D-Bus session, so no window appears on the desktop and the real session is left alone. The game still renders
# on the GPU. Output: run/screenshots/tour_*.png and run/tour/report.md. The tour world is a fresh copy of the
# settings of run/saves/"New World (1)" (override with TOUR_TEMPLATE=<save name>).
# TOUR_GLAMOUR=portraits (or portraits:olive,willow) takes the mod page pictures instead; TOUR_SIZE=3840x2160 renders larger;
# TOUR_PACK=<zip in run/resourcepacks> puts a resource pack on.
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ "${WAYLAND_DISPLAY:-}" == treemendous-tour ]]; then   # inside the hidden display
    exec ./gradlew runTour --console=plain \
        ${TOUR_TEMPLATE:+-Ptour_template="$TOUR_TEMPLATE"} ${TOUR_GLAMOUR:+-Pglamour="$TOUR_GLAMOUR"} ${TOUR_PACK:+-Ptour_pack="$TOUR_PACK"} \
        ${TOUR_SIZE:+-Pshot_width="${TOUR_SIZE%x*}" -Pshot_height="${TOUR_SIZE#*x}"}
fi
size="${TOUR_SIZE:-1920x1080}"
rm -f run/screenshots/tour_*.png run/tour/report.md
exec dbus-run-session -- kwin_wayland --virtual --width "${size%x*}" --height "${size#*x}" --no-lockscreen --xwayland \
    --socket treemendous-tour --exit-with-session "$PWD/tools/tour.sh"
