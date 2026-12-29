#!/bin/sh
# Linux launcher for NeuroPet. Uses an existing Java 8 desktop runtime.
set -eu
cd -- "$(dirname -- "$0")"

if [ -z "${DISPLAY:-}" ]; then
    echo "NeuroPet requires X11 or XWayland (DISPLAY is not set)." >&2
    exit 1
fi
if [ ! -f Neurolings.jar ] || [ ! -d conf ] || [ ! -d img ] || [ ! -d lib ]; then
    echo "Copy Start.sh and the rebuilt Neurolings.jar into the extracted NeuroPet folder." >&2
    exit 1
fi
JAVA=java
if [ -n "${JAVA_HOME:-}" ]; then JAVA="$JAVA_HOME/bin/java"; fi
if ! command -v "$JAVA" >/dev/null 2>&1; then
    echo "Install a Java 8 desktop runtime or set JAVA_HOME to one." >&2
    exit 1
fi
# Java 15+ no longer includes the Nashorn engine used by the original animation code.
case $("$JAVA" -version 2>&1) in
    *'version "1.8.'*) ;;
    *) echo "NeuroPet needs Java 8 (the animation engine uses Nashorn)." >&2; exit 1 ;;
esac
exec "$JAVA" -Xmx512m -Dfile.encoding=UTF-8 -Dsun.java2d.opengl=false -Dsun.java2d.xrender=true -jar Neurolings.jar "$@"
