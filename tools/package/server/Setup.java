import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

/**
 * Finishes the server on its first start: fetches the files we may not ship, checks them, and installs NeoForge. Later starts find
 * everything in place and do nothing. setup.txt lists "sha512 path url", one per line; the installer is the line whose path ends in
 * "-installer.jar".
 */
public final class Setup {
    private Setup() {}

    public static void main(String[] args) throws Exception {
        Path root = Path.of("").toAbsolutePath();
        String neoforge = args[0];
        if (Runtime.version().feature() < 21) {
            fail("Java 21 or newer is needed, this is " + Runtime.version());
        }
        Path marker = root.resolve("libraries/net/neoforged/neoforge/" + neoforge + "/win_args.txt");
        for (String line : Files.readAllLines(root.resolve("setup/setup.txt"))) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] f = line.trim().split("\\s+", 3);
            boolean installer = f[1].endsWith("-installer.jar");
            if (installer && Files.exists(marker)) {
                continue;
            }
            Path file = root.resolve(f[1]);
            fetch(file, f[2], f[0]);
            if (installer) {
                System.out.println("Installing NeoForge " + neoforge + ". This takes a minute or two.");
                String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
                int code = new ProcessBuilder(List.of(java, "-jar", file.toString(), "--installServer", root.toString()))
                    .directory(root.toFile()).redirectErrorStream(true).redirectOutput(root.resolve("setup/install.log").toFile()).start().waitFor();
                if (code != 0 || !Files.exists(marker)) {
                    fail("NeoForge could not be installed; see setup/install.log");
                }
                Files.delete(file);
                for (String left : List.of("run.bat", "run.sh", file.getFileName() + ".log")) { // start.bat and start.sh take their place
                    Files.deleteIfExists(root.resolve(left));
                }
            }
        }
    }

    private static void fetch(Path file, String url, String sha512) throws Exception {
        if (Files.exists(file) && hash(file).equals(sha512)) {
            return;
        }
        System.out.println("Downloading " + file.getFileName());
        Files.createDirectories(file.getParent());
        Path part = file.resolveSibling(file.getFileName() + ".part");
        try (InputStream in = URI.create(url).toURL().openStream()) {
            Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            fail("Could not download " + url + ": " + e);
        }
        if (!hash(part).equals(sha512)) {
            Files.delete(part);
            fail(file.getFileName() + " arrived damaged or was changed at its source. Nothing was installed from it.");
        }
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private static String hash(Path file) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-512");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] b = new byte[1 << 16];
            for (int n; (n = in.read(b)) > 0; ) {
                d.update(b, 0, n);
            }
        }
        return HexFormat.of().formatHex(d.digest());
    }

    private static void fail(String why) {
        System.err.println("SETUP FAILED: " + why);
        System.exit(1);
    }
}
