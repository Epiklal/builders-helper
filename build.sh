#!/usr/bin/env bash
# Baut BuildersHelper.jar ohne Maven/Gradle.
# Kompiliert gegen die AELTESTE unterstuetzte Paper-Version (Java 21), damit das Jar auf allen neueren auch laeuft,
# und prueft danach, ob der Code auch gegen die neueren Paper-Versionen kompiliert.
#
#   PAPER_MIN=/pfad/paper-1.21.11-xxx.jar       (Paper-Server-Jar, im Ordner einmal gestartet -> versions/, libraries/)
#   PAPER_CHECK="/pfad/paper-26.2.jar;/pfad/paper-26.3.jar"   (optional, weitere zum Pruefen, mit ; getrennt)
#   JAVA_HOME=/pfad/zum/jdk-21-oder-neuer
set -euo pipefail
cd "$(dirname "$0")"
VERSION="${VERSION:-$(cat VERSION)}"
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAR="${JAVA_HOME:+$JAVA_HOME/bin/}jar"

classpath() { # Paper-Server-Jar -> Klassenpfad (Server mit Mojang-Namen + seine Bibliotheken, laut Bundler-Listen)
    local jar="$1" dir
    dir="$(dirname "$jar")"
    unzip -p "$jar" META-INF/versions.list | awk -v d="$dir/versions/" -F'\t' '{printf "%s%s:", d, $3}'
    unzip -p "$jar" META-INF/libraries.list | awk -v d="$dir/libraries/" -F'\t' '{printf "%s%s:", d, $3}'
}
mcversion() { unzip -p "$1" META-INF/versions.list | cut -f2; }

rm -rf build && mkdir -p build/stubs build/classes
CP="$(classpath "$PAPER_MIN")"
"$JAVAC" --release 21 -encoding UTF-8 -nowarn -cp "$CP" -d build/stubs $(find stubs -name '*.java')
"$JAVAC" --release 21 -encoding UTF-8 -Xlint:-deprecation -Xlint:-removal -cp "$CP:build/stubs" -d build/classes \
    $(find src/main/java -name '*.java')
cp src/main/resources/* build/classes/
# Pruefsumme des Pakets einpacken (fuer resource-pack.url: auto). Das Zip muss zum Release dieser Version gehoeren.
if [ -f paket/dist/buildershelper-pack.zip ]; then
    sha1sum paket/dist/buildershelper-pack.zip | cut -c1-40 > build/classes/pack.sha1
    echo "   pack.sha1 = $(cat build/classes/pack.sha1)"
else
    echo "!! paket/dist/buildershelper-pack.zip fehlt: url \"auto\" schickt kein Paket"
fi
sed -i "s/\${version}/$VERSION/" build/classes/plugin.yml
"$JAR" --create --file "build/BuildersHelper-$VERSION.jar" -C build/classes .
echo "OK -> build/BuildersHelper-$VERSION.jar (gebaut gegen Paper $(mcversion "$PAPER_MIN"))"

IFS=';' read -ra CHECKS <<<"${PAPER_CHECK:-}"
for s in "${CHECKS[@]}"; do
    [ -n "$s" ] || continue
    mkdir -p build/check
    if "$JAVAC" --release 21 -encoding UTF-8 -nowarn -cp "$(classpath "$s"):build/stubs" -d build/check \
        $(find src/main/java -name '*.java') >build/check.log 2>&1; then
        echo "   kompiliert auch gegen Paper $(mcversion "$s")"
    else
        echo "!! Fehler gegen $s:"; cat build/check.log; exit 1
    fi
    rm -rf build/check
done
