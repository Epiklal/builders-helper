import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * Moves the bundled Bukkit/Paper/Adventure replacement classes into de/bauhilfe/shaded/,
 * so they never clash with other mods that ship the same packages.
 * Usage: java -cp asm.jar:asm-commons.jar Relocate.java <classes dir>
 */
public class Relocate {
    static final List<String> PREFIXES = List.of("org/bukkit/", "io/papermc/", "net/kyori/");
    static final String TARGET = "de/bauhilfe/shaded/";

    static String map(String internal) {
        for (String p : PREFIXES) if (internal.startsWith(p)) return TARGET + internal;
        return internal;
    }

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args[0]);
        Remapper r = new Remapper() {
            @Override public String map(String internalName) { return Relocate.map(internalName); }

            @Override public Object mapValue(Object value) {
                if (value instanceof String s) {
                    String slash = s.replace('.', '/');
                    String m = Relocate.map(slash);
                    if (!m.equals(slash) && s.indexOf('/') < 0 && s.indexOf(' ') < 0) return m.replace('/', '.');
                    return s;
                }
                return super.mapValue(value);
            }
        };
        List<Path> files;
        try (Stream<Path> s = Files.walk(root)) {
            files = s.filter(p -> p.toString().endsWith(".class")).toList();
        }
        int moved = 0;
        for (Path f : files) {
            ClassReader cr = new ClassReader(Files.readAllBytes(f));
            ClassWriter cw = new ClassWriter(0);
            cr.accept(new ClassRemapper(cw, r), 0);
            String name = cr.getClassName();
            String mapped = map(name);
            Path out = root.resolve(mapped + ".class");
            if (!mapped.equals(name)) {
                Files.delete(f);
                moved++;
            }
            Files.createDirectories(out.getParent());
            Files.write(out, cw.toByteArray());
        }
        // leere alte Ordner entfernen
        for (String p : PREFIXES) {
            Path d = root.resolve(p);
            if (Files.exists(d)) {
                try (Stream<Path> s = Files.walk(d)) {
                    for (Path x : s.sorted((a, b) -> b.getNameCount() - a.getNameCount()).toList()) Files.deleteIfExists(x);
                }
            }
        }
        System.out.println("relocated " + moved + " classes");
    }
}
