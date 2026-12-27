import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;

/**
 * Packages the app for the system it runs on, with Java built in. Run it from
 * the project folder with a JDK 21:
 *
 *   java packaging/Package.java            the installer (on Windows this needs WiX 3)
 *   java packaging/Package.java app-image  the app in a folder, without an installer
 *
 * The results go in dist/, with a .jar for computers that already have Java.
 */
public class Package {

    private static final String NAME = "BFVDesktop2";
    private static final Path DIST = Path.of("dist");
    private static final Path WORK = Path.of("out", "package");
    private static final List<String> LIBRARIES = List.of("jSerialComm-2.11.4.jar", "flatlaf-3.8.jar");
    private static final Path BIN = Path.of(System.getProperty("java.home"), "bin");
    /** Lets a new version replace an old one. Never change it. */
    private static final String WINDOWS_UPGRADE_ID = "b7c0c8f2-5a0e-4d0b-9a53-2f6f0b6c1d74";

    public static void main(String[] args) throws Exception {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        boolean windows = os.startsWith("windows");
        boolean mac = os.startsWith("mac");
        String type = args.length > 0 ? args[0] : windows ? "exe" : mac ? "dmg" : "deb";

        delete(WORK);
        delete(DIST);
        Path classes = Files.createDirectories(WORK.resolve("classes"));
        Path input = Files.createDirectories(WORK.resolve("input"));
        Files.createDirectories(DIST);
        compile(classes);
        String version = version(classes);
        checkTag(version);
        Path jar = input.resolve(NAME + ".jar");
        makeJar(classes, jar);
        Files.copy(jar, DIST.resolve(NAME + "-" + version + ".jar"));

        List<String> command = new ArrayList<>(List.of(BIN.resolve("jpackage").toString(),
                "--type", type, "--name", NAME, "--app-version", version,
                "--input", input.toString(), "--main-jar", jar.getFileName().toString(),
                "--main-class", "bfvdesktop2.App", "--add-modules", "java.desktop,java.prefs,jdk.crypto.ec",
                "--description", "Settings and live readings for Bluefly varios", "--vendor", "BlueFlyVario",
                "--icon", Path.of("packaging", windows ? "icon.ico" : mac ? "icon.icns" : "icon.png").toString(),
                "--dest", DIST.toString()));
        if (mac) {
            command.addAll(List.of("--mac-package-identifier", "bfvdesktop2"));
        }
        if (!type.equals("app-image")) {
            if (windows) {
                command.addAll(List.of("--win-per-user-install", "--win-menu", "--win-shortcut",
                        "--win-upgrade-uuid", WINDOWS_UPGRADE_ID,
                        "--license-file", "LICENSE", // without this, the installer has no screens
                        "--resource-dir", installerScreens().toString()));
            } else if (!mac) {
                command.addAll(List.of("--linux-shortcut", "--linux-menu-group", "Utility"));
            }
        }
        run(command);
        if (!type.equals("app-image")) {
            String system = windows ? "windows" : !mac ? "linux"
                    : System.getProperty("os.arch").equals("aarch64") ? "mac-apple-silicon" : "mac-intel";
            // the app's update check uses these names, so do not change them
            rename(type, NAME + "-" + version + "-" + system + "." + type);
        }
        try (Stream<Path> files = Files.list(DIST)) {
            files.forEach(f -> System.out.println("Made " + f));
        }
    }

    /** Adds a tick box to the installer's last screen, to start the app. Returns the folder for jpackage to use. */
    private static Path installerScreens() throws IOException {
        String marker = "<UIRef Id=\"JpUI\"/>";
        String wix = Files.readString(Path.of(URI.create("jrt:/jdk.jpackage/jdk/jpackage/internal/resources/main.wxs")));
        if (!wix.contains(marker)) {
            throw new IllegalStateException("This JDK's installer template has changed. Use a JDK 21");
        }
        Path folder = Files.createDirectories(WORK.resolve("installer"));
        Files.writeString(folder.resolve("main.wxs"), wix.replace(marker, """
                <Property Id="WIXUI_EXITDIALOGOPTIONALCHECKBOXTEXT" Value="Start NAME now"/>
                <Property Id="WIXUI_EXITDIALOGOPTIONALCHECKBOX" Value="1"/>
                <CustomAction Id="StartApp" Directory="INSTALLDIR" ExeCommand="&quot;[INSTALLDIR]NAME.exe&quot;"
                              Return="asyncNoWait"/>
                <UI>
                  <Publish Dialog="ExitDialog" Control="Finish" Event="DoAction"
                           Value="StartApp">WIXUI_EXITDIALOGOPTIONALCHECKBOX = 1 AND NOT Installed</Publish>
                </UI>
                """.replace("NAME", NAME) + marker));
        return folder;
    }

    private static void compile(Path classes) throws Exception {
        Path src = Path.of("src");
        List<String> command = new ArrayList<>(List.of(BIN.resolve("javac").toString(), "--release", "21",
                "-encoding", "UTF-8", "-d", classes.toString(), "-cp", "lib/*"));
        List<Path> files;
        try (Stream<Path> all = Files.walk(src)) {
            files = all.filter(Files::isRegularFile).toList();
        }
        for (Path f : files) {
            if (f.toString().endsWith(".java")) {
                command.add(f.toString());
            } else { // the help page and themes
                Path to = classes.resolve(src.relativize(f));
                Files.createDirectories(to.getParent());
                Files.copy(f, to);
            }
        }
        run(command);
        // so that an old Java can run it, and say that it is too old
        run(List.of(BIN.resolve("javac").toString(), "--release", "8", "-Xlint:-options", "-encoding", "UTF-8",
                "-d", classes.toString(), src.resolve(Path.of("bfvdesktop2", "Launcher.java")).toString()));
    }

    private static String version(Path classes) throws Exception {
        try (URLClassLoader loader = new URLClassLoader(new URL[]{classes.toUri().toURL()})) {
            return (String) loader.loadClass("bfvdesktop2.AppInfo").getField("VERSION").get(null);
        }
    }

    /** On GitHub, a release's tag must match the version in AppInfo. */
    private static void checkTag(String version) {
        String tag = System.getenv("GITHUB_REF_NAME");
        if ("tag".equals(System.getenv("GITHUB_REF_TYPE")) && !("v" + version).equals(tag)) {
            throw new IllegalStateException("The tag is " + tag + " but AppInfo says " + version);
        }
    }

    /** One jar holding the app and its libraries. */
    private static void makeJar(Path classes, Path jar) throws IOException {
        Manifest manifest = new Manifest();
        Attributes main = manifest.getMainAttributes();
        main.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        main.put(Attributes.Name.MAIN_CLASS, "bfvdesktop2.Launcher");
        main.put(Attributes.Name.MULTI_RELEASE, "true"); // FlatLaf has parts for newer Java versions
        try (OutputStream file = Files.newOutputStream(jar);
             JarOutputStream out = new JarOutputStream(file, manifest)) {
            List<Path> own;
            try (Stream<Path> all = Files.walk(classes)) {
                own = all.filter(Files::isRegularFile).toList();
            }
            for (Path f : own) {
                add(out, classes.relativize(f).toString().replace('\\', '/'), Files.readAllBytes(f));
            }
            add(out, "LICENSE", Files.readAllBytes(Path.of("LICENSE")));
            add(out, "jSerialComm-LICENSE.txt", Files.readAllBytes(Path.of("lib", "jSerialComm-LICENSE.txt")));
            add(out, "FlatLaf-LICENSE.txt", Files.readAllBytes(Path.of("lib", "FlatLaf-LICENSE.txt")));
            for (String library : LIBRARIES) {
                addLibrary(out, Path.of("lib", library));
            }
        }
    }

    private static void addLibrary(JarOutputStream out, Path path) throws IOException {
        try (JarFile library = new JarFile(path.toFile())) {
            for (Enumeration<JarEntry> e = library.entries(); e.hasMoreElements(); ) {
                JarEntry entry = e.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || name.equals("META-INF/MANIFEST.MF") || name.equals("META-INF/LICENSE")
                        || name.endsWith("module-info.class") || name.startsWith("Android/")) {
                    continue;
                }
                try (InputStream in = library.getInputStream(entry)) {
                    add(out, name, in.readAllBytes());
                }
            }
        }
    }

    private static void add(JarOutputStream out, String name, byte[] bytes) throws IOException {
        out.putNextEntry(new JarEntry(name));
        out.write(bytes);
        out.closeEntry();
    }

    private static void rename(String type, String name) throws IOException {
        try (Stream<Path> files = Files.list(DIST)) {
            Path made = files.filter(f -> f.toString().endsWith("." + type)).findFirst().orElseThrow();
            Files.move(made, DIST.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void run(List<String> command) throws Exception {
        int code = new ProcessBuilder(command).inheritIO().start().waitFor();
        if (code != 0) {
            throw new IllegalStateException(Path.of(command.get(0)).getFileName() + " failed with code " + code);
        }
    }

    /** Tries for a few seconds, as OneDrive or a virus scanner can briefly hold on to files. */
    private static void delete(Path folder) throws Exception {
        for (int tries = 1; ; tries++) {
            try {
                deleteAll(folder);
                return;
            } catch (IOException e) {
                if (tries == 10) {
                    throw e;
                }
                Thread.sleep(500);
            }
        }
    }

    private static void deleteAll(Path folder) throws IOException {
        if (!Files.exists(folder)) {
            return;
        }
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException {
                deleteOne(f);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
                deleteOne(d);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /** On Windows, jpackage marks some files read-only and OneDrive marks folders. */
    private static void deleteOne(Path p) throws IOException {
        if (File.separatorChar == '\\') {
            Files.setAttribute(p, "dos:readonly", false);
        }
        Files.delete(p);
    }
}
