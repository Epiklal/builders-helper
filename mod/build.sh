#!/usr/bin/env bash
# Builds one Builder's Helper mod jar for Fabric, NeoForge and Forge.
# SERVERS: folder with installed test servers fabric/, neoforge/, forge/ for MC_VERSION.
set -euo pipefail
cd "$(dirname "$0")"
MC_VERSION="${MC_VERSION:-26.3}"
VERSION="${VERSION:-$(cat ../VERSION)}"
SERVERS="${SERVERS:?set SERVERS to the folder with fabric/, neoforge/ and forge/ servers}"
BIN="${JAVA_HOME:+$JAVA_HOME/bin/}"

CP="$SERVERS/fabric/versions/$MC_VERSION/server-$MC_VERSION.jar"
while IFS= read -r j; do CP="$CP:$j"; done < <(
  find "$SERVERS/fabric/libraries" -name '*.jar'
  find "$SERVERS/neoforge/libraries/net/neoforged" -name '*.jar' \( -path '*neoforge-*universal*' -o -path '*fancymodloader/loader*' -o -path '*bus*' \)
  find "$SERVERS/forge/libraries/net/minecraftforge" -name '*.jar' \( -path '*javafmllanguage*' -o -path '*fmlcore*' -o -path '*universal*' -o -path '*eventbus*' \)
)
# MixinExtras API (all three loaders ship it at runtime); take it from Forge's library jar
MX="$(find "$SERVERS/forge/libraries/io/github/llamalad7" -name 'mixinextras-forge-*.jar' | head -1)"
mkdir -p build/lib && unzip -o -q -j "$MX" 'META-INF/jars/MixinExtras-*.jar' -d build/lib
CP="$CP:$(ls build/lib/MixinExtras-*.jar | head -1)"
ASM="$(find "$SERVERS/fabric/libraries/org/ow2/asm" -name 'asm-9*.jar' -o -name 'asm-commons-*.jar' | tr '\n' ':')"

OUT=build/mod-$MC_VERSION
rm -rf "$OUT" && mkdir -p "$OUT/classes"
# shared plugin code + Bukkit replacement layer + loader glue.
# versions/<mc> holds the few classes that differ between Minecraft versions.
# ../stubs (ViaVersion, Settings) are only needed for compiling and are removed again.
{ find ../src/main/java ../stubs shim src "versions/$MC_VERSION" -name '*.java'; } > "$OUT/sources.txt"
"${BIN}javac" --release 25 -nowarn -encoding UTF-8 -cp "$CP" -d "$OUT/classes" @"$OUT/sources.txt"
rm -rf "$OUT/classes/com/viaversion" "$OUT/classes/de/settings"
"${BIN}java" -cp "$ASM" tools/Relocate.java "$OUT/classes"

cp -r resources/. "$OUT/classes/"
for f in ../src/main/resources/*; do
  [ "$(basename "$f")" = plugin.yml ] || cp "$f" "$OUT/classes/"
done
for f in fabric.mod.json META-INF/mods.toml META-INF/neoforge.mods.toml; do
  sed -i "s/\${version}/$VERSION/g; s/\${minecraft}/$MC_VERSION/g" "$OUT/classes/$f"
done
echo "$VERSION" > "$OUT/classes/bauhilfe-version.txt"
# SHA-1 des Ressourcenpakets, damit resource-pack.url: "auto" auch in der Mod geht (wie im Plugin-build.sh)
if [ -f ../paket/dist/buildershelper-pack.zip ]; then
  sha1sum ../paket/dist/buildershelper-pack.zip | cut -c1-40 > "$OUT/classes/pack.sha1"
fi
printf 'MixinConfigs: buildershelper.mixins.json\nImplementation-Version: %s\n' "$VERSION" > "$OUT/manifest.txt"
"${BIN}jar" --create --file "build/BuildersHelper-mod-$VERSION+mc$MC_VERSION.jar" --manifest "$OUT/manifest.txt" -C "$OUT/classes" .
echo "build/BuildersHelper-mod-$VERSION+mc$MC_VERSION.jar"
