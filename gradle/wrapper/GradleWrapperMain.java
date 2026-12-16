package org.gradle.wrapper;

/**
 * Small, inspectable bootstrap for this classroom project.
 * Downloads the pinned official Gradle distribution, checks the SHA-256 digest,
 * unpacks into the user's Gradle cache, then launches Gradle.
 * This is not the official Gradle Wrapper JAR; see README.md.
 */
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

public final class GradleWrapperMain {
    private static final String VERSION = "8.9";
    private static final String DOWNLOAD = "https://services.gradle.org/distributions/gradle-8.9-bin.zip";
    private static final String SHA256 = "d725d707bfabd4dfdc958c624003b3c80accc03f7037b5122c4b1d0ef15cecab";
    public static void main(String[] args) throws Exception {
        String userHome = System.getenv("GRADLE_USER_HOME");
        if (userHome == null || userHome.isEmpty()) {
            userHome = System.getProperty("user.home") + File.separator + ".gradle";
        }
        Path cache = Paths.get(userHome,"wrapper","dists","salkkamalkka-8.9");
        Path gradleHome = cache.resolve("gradle-"+VERSION);
        boolean windows = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
        Path launcher = gradleHome.resolve("bin").resolve(windows ? "gradle.bat" : "gradle");
        if (!Files.isRegularFile(launcher)) {
            Files.createDirectories(cache);
            Path zip = cache.resolve("gradle-"+VERSION+"-bin.zip");
            if (Files.exists(zip) && !isValid(zip)) Files.delete(zip);
            if (!Files.exists(zip)) {
                System.out.println("Downloading official Gradle 8.9 distribution (first run requires internet)...");
                Path tempFile = cache.resolve("distribution.part");
                URL url = new URL(DOWNLOAD);
                URLConnection con = url.openConnection();
                con.setConnectTimeout(45000);
                con.setReadTimeout(120000);
                try (InputStream in = new BufferedInputStream(con.getInputStream())) {
                    Files.copy(in,tempFile,StandardCopyOption.REPLACE_EXISTING);
                }
                if (!isValid(tempFile)) throw new IOException("Gradle distribution SHA-256 verification failed");
                Files.move(tempFile,zip,StandardCopyOption.REPLACE_EXISTING);
            }
            Path unpacked = cache.resolve("extracting-8.9");
            if (Files.exists(unpacked)) deleteDir(unpacked);
            Files.createDirectories(unpacked);
            unzip(zip,unpacked);
            Path newHome = unpacked.resolve("gradle-"+VERSION);
            if (!Files.isRegularFile(newHome.resolve("bin").resolve(windows?"gradle.bat":"gradle"))) {
                throw new IOException("Gradle archive is missing the Gradle launcher");
            }
            if (Files.exists(gradleHome)) deleteDir(gradleHome);
            Files.move(newHome,gradleHome,StandardCopyOption.REPLACE_EXISTING);
            deleteDir(unpacked);
        }
        if (!windows) launcher.toFile().setExecutable(true);
        List<String> cmd = new ArrayList<>();
        if (windows) { cmd.add("cmd.exe");cmd.add("/c");cmd.add(launcher.toAbsolutePath().toString()); }
        else cmd.add(launcher.toAbsolutePath().toString());
        Collections.addAll(cmd,args);
        ProcessBuilder pb = new ProcessBuilder(cmd).inheritIO();
        int exit = pb.start().waitFor();
        if(exit != 0) System.exit(exit);
    }
    private static boolean isValid(Path file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[65536];int n;
            while ((n=in.read(buffer))!=-1) md.update(buffer,0,n);
        }
        StringBuilder sb=new StringBuilder();
        for(byte b:md.digest())sb.append(String.format("%02x", b&255));
        return SHA256.equals(sb.toString());
    }
    private static void unzip(Path zip, Path dest) throws IOException {
        try (ZipInputStream zin=new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry entry;
            while((entry=zin.getNextEntry())!=null) {
                Path out=dest.resolve(entry.getName()).normalize();
                if (!out.startsWith(dest)) throw new IOException("Unsafe ZIP path: "+entry.getName());
                if(entry.isDirectory())Files.createDirectories(out);
                else {Files.createDirectories(out.getParent());Files.copy(zin,out,StandardCopyOption.REPLACE_EXISTING);}
                zin.closeEntry();
            }
        }
    }
    private static void deleteDir(Path path) throws IOException {
        if(!Files.exists(path))return;
        try(java.util.stream.Stream<Path> stream=Files.walk(path)){
            for(Path f:(Iterable<Path>)stream.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(f);
        }
    }
}
