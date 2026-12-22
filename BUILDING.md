# Building Builder's Helper

No Gradle or Maven needed. `build.sh` compiles against the oldest supported Paper version and can check the newer ones:

```bash
PAPER_MIN=/path/to/paper-1.21.11-117.jar \
PAPER_CHECK="/path/to/paper-26.2.jar;/path/to/paper-26.3.jar" \
JAVA_HOME=/path/to/jdk-21-or-newer ./build.sh
```

Each Paper jar must have been started once in its folder, so that `versions/` and `libraries/` exist.

The resource pack is built from the Minecraft client jar and the block report of the server (`java -DbundlerMainClass=net.minecraft.data.Main -jar server.jar --reports`):

```bash
cd paket
python3 -I erzeugen.py 26.3.jar generated/reports/blocks.json ../src/main/java/de/bauhilfe/CustomMaterials.java dist/buildershelper-pack.zip
```

The pack contains only model files, no Mojang textures.

The mod jar is built by `mod/build.sh`, once per Minecraft version. It needs one installed server per loader for that version, each started once, in the folders `fabric/`, `neoforge/` and `forge/` below `SERVERS`:

```bash
MC_VERSION=26.4.1 SERVERS=/path/to/servers-26.4.1 JAVA_HOME=/path/to/jdk-25 mod/build.sh
```

The few classes that differ between Minecraft versions (block sounds, command arguments, two mixin targets) are in `mod/versions/<minecraft>/`.

The script compiles the plugin sources together with `mod/shim`, a small replacement for the parts of the Bukkit and Paper API that the plugin uses, and moves these classes to `de.bauhilfe.shaded` so they can't clash with other mods.
