package ke.kigo.rill;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * The website build's updater. Once Rill is on Google Play (rill.kigo.ke/play.json says so), it stops
 * downloading and points to the Play Store instead, whose build has the same key and a higher version
 * code, so it installs over this one. Phones without the Play Store keep updating from here.
 *
 * <p>Until then it keeps Rill current from its GitHub releases. Checks the latest release, downloads the APK in the
 * background, and only offers it once its SHA-256 matches the published checksum and it is signed
 * with the same key as the installed app. Installing always needs the user's confirmation.
 */
final class Updater {
    static final boolean BY_PLAY = false;
    static final String ACTION_UPDATE = "ke.kigo.rill.UPDATE";
    static final String UPDATES = "https://rill.kigo.ke/api/update";
    private static final String PLAY = "https://rill.kigo.ke/play.json";
    static final String STORE = "com.android.vending";
    private static final String PREFS = "updates";
    private static final String CHANNEL = "updates";
    private static final int JOB_ID = 41;
    private static final int NOTIFICATION_ID = 5;
    private static final long MAX_APK = 25_000_000;
    private static final long MAX_TEXT = 1_000_000;
    private static final long CHECK_EVERY = TimeUnit.HOURS.toMillis(6);

    record Ready(String version, String notes, File apk) {}

    enum Outcome { UP_TO_DATE, READY, MOVED, OFFLINE, BUSY, FAILED }

    /** The update server answered, but not with what we asked for. */
    private static final class Refused extends IOException {
        final int code;
        Refused(int code) { super("HTTP " + code); this.code = code; }
    }

    private Updater() {}

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean automatic(Context context) {
        return prefs(context).getBoolean("auto", true);
    }

    static void setAutomatic(Context context, boolean on) {
        prefs(context).edit().putBoolean("auto", on).apply();
        if (on) schedule(context);
        else {
            JobScheduler jobs = context.getSystemService(JobScheduler.class);
            if (jobs != null) jobs.cancel(JOB_ID);
        }
    }

    /** Twice a day on any network, surviving reboots. Harmless to call repeatedly. */
    static void schedule(Context context) {
        if (!automatic(context)) return;
        try {
            JobScheduler jobs = context.getSystemService(JobScheduler.class);
            if (jobs == null || jobs.getPendingJob(JOB_ID) != null) return;
            jobs.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(context, UpdateJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(TimeUnit.HOURS.toMillis(12), TimeUnit.HOURS.toMillis(2))
                    .setPersisted(true)
                    .build());
        } catch (RuntimeException refused) {
            // Updates are a convenience. If the system refuses the job, Rill still checks when it's opened.
        }
    }

    static boolean due(Context context) {
        return automatic(context) && System.currentTimeMillis() - prefs(context).getLong("checked", 0) > CHECK_EVERY;
    }

    static long lastChecked(Context context) {
        return prefs(context).getLong("checked", 0);
    }

    /** Rill is on Google Play and this phone has the Play Store, so updates come from there now. */
    static boolean moved(Context context) {
        return prefs(context).getBoolean("play", false) && hasStore(context);
    }

    private static boolean hasStore(Context context) {
        try {
            return context.getPackageManager().getApplicationInfo(STORE, 0).enabled;
        } catch (PackageManager.NameNotFoundException none) {
            return false;
        }
    }

    /** Reads whether Rill is on Google Play yet. No answer keeps the last one. */
    private static void checkPlay(Context context) {
        try {
            boolean live = new org.json.JSONObject(text(PLAY)).getBoolean("live");
            prefs(context).edit().putBoolean("play", live).apply();
        } catch (IOException | org.json.JSONException unknown) {
            // Offline, or not published. The next check asks again.
        }
    }

    /** Whether Android lets Rill install its own updates. */
    static boolean allowed(Context context) {
        return context.getPackageManager().canRequestPackageInstalls();
    }

    /** A verified download waiting to be installed, or null. */
    static Ready ready(Context context) {
        if (moved(context)) return null;
        SharedPreferences prefs = prefs(context);
        String version = prefs.getString("version", null);
        File apk = new File(dir(context), "rill-update.apk");
        if (version == null || !apk.isFile() || compare(version, installedVersion(context)) <= 0) return null;
        return new Ready(version, prefs.getString("notes", ""), apk);
    }

    /** Deletes a download that is no longer newer than what's installed, such as after updating. */
    static void tidy(Context context) {
        try {
            tidyNow(context);
        } catch (RuntimeException ignored) {
            // A stale download is harmless; never fail app start over it.
        }
    }

    private static void tidyNow(Context context) {
        String version = prefs(context).getString("version", null);
        if (version != null && compare(version, installedVersion(context)) <= 0) {
            File[] files = dir(context).listFiles();
            if (files != null) for (File file : files) file.delete();
            prefs(context).edit().remove("version").remove("notes").apply();
            context.getSystemService(NotificationManager.class).cancel(NOTIFICATION_ID);
        }
    }

    /** Network work: call off the main thread. */
    static synchronized Outcome check(Context context) {
        tidy(context);
        checkPlay(context);
        if (moved(context)) {
            prefs(context).edit().putLong("checked", System.currentTimeMillis()).apply();
            announceMove(context);
            return Outcome.MOVED;
        }
        try {
            String version = latestVersion();
            prefs(context).edit().putLong("checked", System.currentTimeMillis()).apply();
            if (compare(version, installedVersion(context)) <= 0) return Outcome.UP_TO_DATE;
            if (ready(context) != null && version.equals(ready(context).version())) return Outcome.READY;
            String base = UPDATES + "?version=" + version + "&file=";
            String apkUrl = base + "apk", sumUrl = base + "apk.sha256";
            String expected = text(sumUrl).trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
            if (!expected.matches("[0-9a-f]{64}")) return Outcome.FAILED;

            File folder = dir(context);
            File partial = new File(folder, "download.part");
            String actual = download(apkUrl, partial);
            if (!actual.equals(expected) || !sameApp(context, partial)) {
                partial.delete();
                return Outcome.FAILED;
            }
            File apk = new File(folder, "rill-update.apk");
            if (!partial.renameTo(apk)) return Outcome.FAILED;
            String notes;
            try {
                notes = text(base + "notes.txt");
            } catch (IOException none) {
                notes = "";
            }
            if (notes.length() > 1200) notes = notes.substring(0, 1200) + "…";
            prefs(context).edit().putString("version", version).putString("notes", notes).apply();
            announce(context, version);
            return Outcome.READY;
        } catch (Refused refused) {
            return refused.code == 403 || refused.code == 429 || refused.code >= 500 ? Outcome.BUSY : Outcome.FAILED;
        } catch (IOException offline) {
            return Outcome.OFFLINE;
        } catch (RuntimeException | LinkageError broken) {
            // Never let an update check take the app down.
            return Outcome.FAILED;
        }
    }

    /** Hands the verified APK to Android's installer, which asks the user to confirm. */
    static void install(Context context, Ready ready) throws IOException {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        params.setSize(ready.apk().length());
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = new FileInputStream(ready.apk());
                 OutputStream out = session.openWrite("rill.apk", 0, ready.apk().length())) {
                in.transferTo(out);
                session.fsync(out);
            }
            Intent status = new Intent(context, UpdateStatus.class).setPackage(context.getPackageName());
            PendingIntent callback = PendingIntent.getBroadcast(context, id, status,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            session.commit(callback.getIntentSender());
        }
    }

    /** Installer callbacks can disappear when Android replaces the process. Both paths
     * converge here and only act on the version downloaded by the in-app updater. */
    static synchronized void installed(Context context) {
        String version = installedVersion(context);
        SharedPreferences state = prefs(context);
        if (!version.equals(state.getString("version", null))
                || version.equals(state.getString("reopened", null))) return;
        state.edit().putString("reopened", version).apply();
        Intent open = new Intent(context, MainActivity.class).setAction(Intent.ACTION_MAIN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        // A blocked background start can return normally. MainActivity.tidy clears the
        // notification on a successful launch, otherwise the user can tap to resume.
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        try {
            if (manager != null && manager.areNotificationsEnabled()) {
                manager.createNotificationChannel(new NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT));
                manager.notify(NOTIFICATION_ID, new Notification.Builder(context, CHANNEL)
                        .setSmallIcon(R.drawable.ic_stat_rill).setContentTitle("Rill " + version + " installed")
                        .setContentText("Tap to open Rill").setAutoCancel(true).setOnlyAlertOnce(true)
                        .setContentIntent(PendingIntent.getActivity(context, 1, open, PendingIntent.FLAG_IMMUTABLE))
                        .build());
            }
        } catch (SecurityException denied) {
            // Notification access is optional.
        }
        try {
            if (!context.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked()) context.startActivity(open);
        } catch (SecurityException blocked) {
            // Android can require a tap on the notification.
        }
    }

    /** One notification that updates now come from Google Play. A tap opens Rill's page there. */
    private static void announceMove(Context context) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (prefs(context).getBoolean("playAnnounced", false)
                || notifications == null || !notifications.areNotificationsEnabled()) return;
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + context.getPackageName()))
                .setPackage(STORE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            notifications.notify(NOTIFICATION_ID, new Notification.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_rill)
                    .setColor(0xff2f7cf6)
                    .setContentTitle("Rill is now on Google Play")
                    .setContentText("Tap here, then tap Update")
                    .setContentIntent(PendingIntent.getActivity(context, 2, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                    .setAutoCancel(true)
                    .build());
            prefs(context).edit().putBoolean("playAnnounced", true).apply();
        } catch (SecurityException noPermission) {
            // Home shows it instead.
        }
    }

    private static void announce(Context context, String version) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (notifications == null || !notifications.areNotificationsEnabled()) return;
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(context, MainActivity.class).setAction(ACTION_UPDATE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setColor(0xff2f7cf6)
                .setContentTitle("Rill " + version + " is ready")
                .setContentText("Tap to install")
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .setAutoCancel(true)
                .build();
        try {
            notifications.notify(NOTIFICATION_ID, notification);
        } catch (SecurityException noPermission) {
            // Rill shows the update when it's next opened instead.
        }
    }

    private static boolean sameApp(Context context, File apk) {
        PackageManager pm = context.getPackageManager();
        PackageManager.PackageInfoFlags flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES);
        PackageInfo candidate = pm.getPackageArchiveInfo(apk.getPath(), flags);
        if (candidate == null || candidate.signingInfo == null || !context.getPackageName().equals(candidate.packageName)) return false;
        try {
            PackageInfo installed = pm.getPackageInfo(context.getPackageName(), flags);
            if (candidate.getLongVersionCode() <= installed.getLongVersionCode()) return false;
            Signature[] ours = installed.signingInfo.getApkContentsSigners();
            Signature[] theirs = candidate.signingInfo.getApkContentsSigners();
            return ours.length > 0 && Arrays.equals(ours, theirs);
        } catch (PackageManager.NameNotFoundException impossible) {
            return false;
        }
    }

    private static File dir(Context context) {
        File folder = new File(context.getCacheDir(), "updates");
        folder.mkdirs();
        return folder;
    }

    static String installedVersion(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException impossible) {
            return "0";
        }
    }

    /** Compares dotted versions numerically, so 0.10.0 is newer than 0.9.0. */
    static int compare(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? number(x[i]) : 0, q = i < y.length ? number(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }

    private static int number(String part) {
        String digits = part.replaceAll("\\D.*$", "");
        return digits.isEmpty() ? 0 : Integer.parseInt(digits);
    }

    private static String latestVersion() throws IOException {
        String version = text(UPDATES).trim();
        if (!version.matches("[0-9]{1,8}[.][0-9]{1,8}[.][0-9]{1,8}")) throw new Refused(502);
        return version;
    }

    private static HttpURLConnection open(String url) throws IOException {
        if (!url.startsWith("https://")) throw new IOException("Not HTTPS");
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(30_000);
        connection.setRequestProperty("User-Agent", "Rill-updater");
        connection.setInstanceFollowRedirects(true);
        if (connection.getResponseCode() != 200) throw new Refused(connection.getResponseCode());
        return connection;
    }

    private static String text(String url) throws IOException {
        HttpURLConnection connection = open(url);
        try (InputStream in = connection.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            for (int read; (read = in.read(buffer)) != -1; ) {
                if (bytes.size() + read > MAX_TEXT) throw new IOException("Too large");
                bytes.write(buffer, 0, read);
            }
            return bytes.toString(StandardCharsets.UTF_8);
        } finally {
            connection.disconnect();
        }
    }

    private static String download(String url, File target) throws IOException {
        HttpURLConnection connection = open(url);
        try (InputStream in = connection.getInputStream(); OutputStream out = new FileOutputStream(target)) {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[16384];
            long total = 0;
            for (int read; (read = in.read(buffer)) != -1; ) {
                total += read;
                if (total > MAX_APK) throw new IOException("Too large");
                sha.update(buffer, 0, read);
                out.write(buffer, 0, read);
            }
            StringBuilder hex = new StringBuilder(64);
            for (byte b : sha.digest()) hex.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IOException(impossible);
        } finally {
            connection.disconnect();
        }
    }
}
