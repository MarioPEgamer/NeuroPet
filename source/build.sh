#!/bin/sh
# Builds Neurolings.jar. Needs a JDK 8 (set JAVA_HOME, or have javac on the PATH).
set -e
cd "$(dirname "$0")"
J=${JAVA_HOME:+$JAVA_HOME/bin/}
SEP=:; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) SEP=';';; esac
rm -rf build && mkdir -p build/java build/classes
cp -r engine/src/. build/java/      # the engine as it was ...
cp -r src/. build/java/             # ... and our files over it
cp -r resources/. build/classes/
find build/java -name '*.java' > build/files.txt
"${J}javac" -encoding UTF-8 -nowarn -source 8 -target 8 -cp "lib/AbsoluteLayout.jar${SEP}lib/jna.jar${SEP}lib/jna-platform.jar${SEP}lib/nimrodlf.jar" -d build/classes @build/files.txt
"${J}jar" cfm Neurolings.jar MANIFEST.MF -C build/classes .
echo "Done: Neurolings.jar"
