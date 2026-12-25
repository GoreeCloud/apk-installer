import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.content.pm.SigningInfoException;
import android.os.Build;
import android.os.Looper;
import android.system.Os;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;

/**
 * Asks this Android version about the signers of an app in parts, in the two ways Android offers.
 * FOLDER reads all parts as one app. FILES verifies each part by itself (Android 15 and later).
 * The app may only use a way that gives the expected answer here, because a wrong answer would
 * look like a match. Reads invented test files. Installs nothing.
 *
 * Use: app_process / PartSignerProbe NAME=EXPECTED:PART,PART ...
 */
public final class PartSignerProbe {
    private static PackageManager pm;

    @SuppressWarnings("deprecation")
    private static String folder(String[] parts) throws Exception {
        int flags = PackageManager.GET_SIGNATURES | (Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : 0);
        File folder = Files.createTempDirectory(new File("/data/local/tmp").toPath(), "gc-signers-").toFile();
        File[] links = new File[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) {
                links[i] = new File(folder, "part-" + i + ".apk");
                Os.symlink(new File(parts[i]).getAbsolutePath(), links[i].getAbsolutePath());
            }
            PackageInfo plain = pm.getPackageArchiveInfo(folder.getAbsolutePath(), 0);
            int splits = plain == null || plain.splitNames == null ? 0 : plain.splitNames.length;
            if (plain == null || splits != parts.length - 1) return "UNREADABLE";
            return pm.getPackageArchiveInfo(folder.getAbsolutePath(), flags) == null ? "REFUSED" : "ACCEPTED";
        } finally {
            for (File link : links) if (link != null) link.delete();
            folder.delete();
        }
    }

    private static String files(String[] parts) {
        HashSet<Signature> first = null;
        for (String part : parts) {
            SigningInfo info;
            try {
                info = PackageManager.getVerifiedSigningInfo(part, SigningInfo.VERSION_JAR);
            } catch (SigningInfoException e) {
                return "REFUSED";
            }
            HashSet<Signature> signers = new HashSet<>(Arrays.asList(info.getApkContentsSigners()));
            if (first == null) first = signers;
            else if (!first.equals(signers)) return "REFUSED";
        }
        return "ACCEPTED";
    }

    public static void main(String[] args) throws Exception {
        Looper.prepareMainLooper();
        Class<?> thread = Class.forName("android.app.ActivityThread");
        Object system = thread.getMethod("systemMain").invoke(null);
        pm = ((Context) thread.getMethod("getSystemContext").invoke(system)).getPackageManager();
        int sdk = Build.VERSION.SDK_INT, folder = 0, files = 0;
        for (String arg : args) {
            String name = arg.substring(0, arg.indexOf('='));
            String expected = arg.substring(arg.indexOf('=') + 1, arg.indexOf(':'));
            String[] parts = arg.substring(arg.indexOf(':') + 1).split(",");
            String a = folder(parts), b = sdk >= 35 ? files(parts) : "NOT_OFFERED";
            System.out.println("PART_SIGNERS: API" + sdk + " " + name + " FOLDER " + a + " FILES " + b);
            if (a.equals(expected)) folder++;
            if (b.equals(expected)) files++;
        }
        System.out.println("PART_SIGNERS: API" + sdk + " FOLDER " + folder + "/" + args.length);
        System.out.println("PART_SIGNERS: API" + sdk + " FILES " + files + "/" + args.length);
        System.out.flush();
        // The system context keeps threads alive.
        Runtime.getRuntime().halt(0);
    }
}
