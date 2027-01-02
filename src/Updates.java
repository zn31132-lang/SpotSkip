package local.spotskip;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

public final class Updates extends JobService {
  static final long DAY = TimeUnit.DAYS.toMillis(1);
  static final int JOB = 3702, NOTICE = 37;
  static final ExecutorService worker = Executors.newSingleThreadExecutor();
  static volatile String activity = "", message = "";
  static volatile String current;
  private volatile JobParameters running;

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("updates", 0);
  }

  static String version(Context c) {
    try {
      if (current == null)
        current = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
      return current;
    } catch (PackageManager.NameNotFoundException e) {
      throw new IllegalStateException(e);
    }
  }

  static String available(Context c) {
    String latest = prefs(c).getString("latest", "");
    return Release.newer(latest, version(c)) ? latest : "";
  }

  static boolean automatic(Context c) {
    return prefs(c).getBoolean("automatic", true);
  }

  static void schedule(Context c) {
    JobScheduler jobs = c.getSystemService(JobScheduler.class);
    if (!automatic(c)) {
      jobs.cancel(JOB);
      c.getSystemService(NotificationManager.class).cancel(NOTICE);
      return;
    }
    if (jobs.getPendingJob(JOB) == null) {
      jobs.schedule(
          new JobInfo.Builder(JOB, new ComponentName(c, Updates.class))
              .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
              .setPeriodic(DAY)
              .setPersisted(true)
              .build());
    }
  }

  static void installed(Context c) {
    c.getSystemService(NotificationManager.class).cancel(NOTICE);
    prefs(c)
        .edit()
        .remove("latest")
        .remove("notified")
        .remove("attempt")
        .remove("checked")
        .remove("ready")
        .apply();
    new File(c.getCacheDir(), "pending.apk").delete();
    UpdateFile.file(c).delete();
  }

  static void checkIfDue(Context c) {
    long age = System.currentTimeMillis() - prefs(c).getLong("attempt", 0);
    if (automatic(c) && (age < 0 || age >= DAY)) check(c.getApplicationContext(), false, null);
  }

  private static void notifyOnce(Context c, String v) {
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    if (!automatic(c)
        || !nm.areNotificationsEnabled()
        || v.equals(prefs(c).getString("notified", ""))) return;
    nm.createNotificationChannel(
        new NotificationChannel("updates", "版本更新", NotificationManager.IMPORTANCE_DEFAULT));
    PendingIntent open =
        PendingIntent.getActivity(
            c,
            NOTICE,
            new Intent(c, Home.class).setAction("local.spotskip.UPDATE"),
            PendingIntent.FLAG_IMMUTABLE);
    nm.notify(
        NOTICE,
        new Notification.Builder(c, "updates")
            .setSmallIcon(R.drawable.icon)
            .setContentTitle("轻跳 " + v + " 已发布")
            .setContentText("点此查看更新并下载，安装前需要你确认。")
            .setAutoCancel(true)
            .setContentIntent(open)
            .build());
    prefs(c).edit().putString("notified", v).apply();
  }

  private static HttpsURLConnection connect(URI uri) throws IOException {
    if (!Release.allowed(uri)) throw new IOException("Unexpected update host");
    HttpsURLConnection h = (HttpsURLConnection) uri.toURL().openConnection();
    h.setConnectTimeout(10000);
    h.setReadTimeout(15000);
    h.setUseCaches(false);
    h.setInstanceFollowRedirects(false);
    h.setRequestProperty("User-Agent", "SpotSkip Android");
    h.setRequestProperty("Accept-Encoding", "identity");
    return h;
  }

  private static boolean redirect(int code) {
    return code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
  }

  // The canonical latest URL redirects to the stable tag. No GitHub token needed.
  static String latest() throws IOException {
    URI url = URI.create(Release.BASE + "latest");
    HttpsURLConnection h = connect(url);
    try {
      if (!redirect(h.getResponseCode())) throw new IOException("Release unavailable");
      String location = h.getHeaderField("Location");
      String v = location == null ? "" : Release.fromLocation(url.resolve(location).toString());
      if (v.isEmpty()) throw new IOException("Invalid release tag");
      return v;
    } finally {
      h.disconnect();
    }
  }

  static synchronized void check(Context c, boolean manual, Runnable done) {
    if (!activity.isEmpty() || (!manual && !automatic(c))) {
      if (done != null) Core.ui.post(done);
      return;
    }
    activity = "正在检查 GitHub 正式版…";
    message = "";
    prefs(c).edit().putLong("attempt", System.currentTimeMillis()).apply();
    worker.execute(
        () -> {
          try {
            String v = latest();
            prefs(c)
                .edit()
                .putString("latest", v)
                .putLong("checked", System.currentTimeMillis())
                .apply();
            if (Release.newer(v, version(c))) {
              if (!manual) notifyOnce(c, v);
            } else {
              c.getSystemService(NotificationManager.class).cancel(NOTICE);
            }
          } catch (Exception e) {
            message = "无法检查 GitHub，请稍后重试";
          } finally {
            activity = "";
            if (done != null) Core.ui.post(done);
          }
        });
  }

  public boolean onStartJob(JobParameters p) {
    if (!automatic(this)) return false;
    long age = System.currentTimeMillis() - prefs(this).getLong("checked", 0);
    if (age >= 0 && age < DAY / 2) return false;
    running = p;
    check(
        getApplicationContext(),
        false,
        () -> {
          if (running == p) {
            running = null;
            jobFinished(p, false);
          }
        });
    return true;
  }

  public boolean onStopJob(JobParameters p) {
    running = null;
    return false;
  }

  private static void fetch(String v, String name, int limit, OutputStream output)
      throws IOException {
    if (!Release.VERSION.matcher(v).matches()) throw new IOException();
    URI url = URI.create(Release.BASE + "download/v" + v + "/" + name);
    long start = SystemClock.elapsedRealtime();
    for (int attempt = 0; attempt < 5; attempt++) {
      HttpsURLConnection h = connect(url);
      try {
        int code = h.getResponseCode();
        if (redirect(code)) {
          String location = h.getHeaderField("Location");
          if (location == null) throw new IOException();
          url = url.resolve(location);
          continue;
        }
        long length = h.getContentLengthLong();
        if (code != 200 || length > limit) throw new IOException();
        try (InputStream input = h.getInputStream()) {
          byte[] buf = new byte[32768];
          int bytes = 0, count;
          while ((count = input.read(buf)) != -1) {
            bytes += count;
            if (bytes > limit || SystemClock.elapsedRealtime() - start > 120000)
              throw new IOException();
            output.write(buf, 0, count);
            if (name.equals(Release.APK) && length > 0)
              activity = "正在下载 " + v + " · " + (100L * bytes / length) + "%";
          }
          if (bytes == 0 || length >= 0 && bytes != length) throw new IOException();
          return;
        }
      } finally {
        h.disconnect();
      }
    }
    throw new IOException();
  }

  static void verify(Context c, File file, String v, String expected) throws Exception {
    MessageDigest md = MessageDigest.getInstance("SHA-256");
    try (InputStream input = new FileInputStream(file)) {
      byte[] buf = new byte[32768];
      int n;
      while ((n = input.read(buf)) != -1) md.update(buf, 0, n);
    }
    StringBuilder sum = new StringBuilder();
    for (byte b : md.digest()) sum.append(String.format(Locale.ROOT, "%02x", b & 255));
    if (!expected.equalsIgnoreCase(sum.toString())) throw new SecurityException();
    PackageManager pm = c.getPackageManager();
    PackageInfo here =
        pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
    PackageInfo next =
        pm.getPackageArchiveInfo(file.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
    if (next == null
        || !here.packageName.equals(next.packageName)
        || !v.equals(next.versionName)
        || next.getLongVersionCode() <= here.getLongVersionCode()
        || !Release.newer(v, here.versionName)
        || here.signingInfo == null
        || next.signingInfo == null
        || here.signingInfo.hasMultipleSigners()
        || next.signingInfo.hasMultipleSigners()
        || !Arrays.equals(
            here.signingInfo.getApkContentsSigners(), next.signingInfo.getApkContentsSigners()))
      throw new SecurityException();
  }

  static boolean ready(Context c, String v) {
    return !v.isEmpty() && v.equals(prefs(c).getString("ready", "")) && UpdateFile.file(c).isFile();
  }

  static synchronized void download(Context c, String v) {
    if (!activity.isEmpty() || v.isEmpty() || !v.equals(available(c))) return;
    activity = "正在下载 " + v + "…";
    message = "";
    worker.execute(
        () -> {
          File temp = new File(c.getCacheDir(), "pending.apk");
          try {
            ByteArrayOutputStream sums = new ByteArrayOutputStream();
            fetch(v, "SHA256SUMS.txt", 16384, sums);
            String digest = Release.sum(sums.toString("UTF-8"));
            if (digest.isEmpty()) throw new SecurityException();
            try (FileOutputStream out = new FileOutputStream(temp)) {
              fetch(v, Release.APK, Release.LIMIT, out);
            }
            activity = "正在核对安装包和签名…";
            verify(c, temp, v, digest);
            if (!temp.renameTo(UpdateFile.file(c))) throw new IOException();
            prefs(c).edit().putString("ready", v).apply();
          } catch (SecurityException e) {
            message = "文件、版本或签名不匹配，已拒绝安装";
          } catch (Exception e) {
            message = "下载失败，请检查网络和存储空间后重试";
          } finally {
            temp.delete();
            activity = "";
          }
        });
  }

  static void install(Activity a) {
    if (!ready(a, available(a))) return;
    try {
      if (!a.getPackageManager().canRequestPackageInstalls()) {
        new AlertDialog.Builder(a)
            .setTitle("允许轻跳发起更新？")
            .setMessage("安卓需要你允许轻跳安装未知应用。仅在信任此版本时开启，返回后再点安装。更新后可以撤销该权限。")
            .setNegativeButton("取消", null)
            .setPositiveButton(
                "前往设置",
                (d, i) -> {
                  try {
                    a.startActivity(
                        new Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + a.getPackageName())));
                  } catch (RuntimeException e) {
                    message = "请在系统设置中允许轻跳安装未知应用";
                  }
                })
            .show();
        return;
      }
      a.startActivity(
          new Intent(Intent.ACTION_VIEW)
              .setDataAndType(UpdateFile.URI, UpdateFile.TYPE)
              .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    } catch (RuntimeException e) {
      message = "系统未能打开安装器，请检查安装权限";
    }
  }
}
