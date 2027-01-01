package local.spotskip;

import android.app.job.*;
import android.content.*;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import java.util.concurrent.*;

public class Recovery extends JobService {
  static final ExecutorService worker = Executors.newSingleThreadExecutor();
  static volatile boolean busy;
  static final String WIFI = "adb_wifi_enabled", OWN = "opened_here";
  static final int JOB = 3701;
  static volatile String state = "";
  static long nextTry;
  static ConnectivityManager.NetworkCallback callback;

  static boolean enabled(Context c) {
    return Core.on(c)
        && Core.prefs(c).getBoolean("paired", false)
        && Core.prefs(c).getBoolean("auto", false);
  }

  static boolean canWrite(Context c) {
    return c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == 0;
  }

  static boolean wireless(Context c) {
    return Settings.Global.getInt(c.getContentResolver(), WIFI, 0) == 1;
  }

  static boolean usb(Context c) {
    return Settings.Global.getInt(c.getContentResolver(), "adb_enabled", 0) == 1;
  }

  static boolean allowed(Context c) {
    return canWrite(c) && usb(c);
  }

  static boolean wifi(Context c) {
    ConnectivityManager mgr = c.getSystemService(ConnectivityManager.class);
    for (Network n : mgr.getAllNetworks()) {
      NetworkCapabilities cap = mgr.getNetworkCapabilities(n);
      if (cap != null
          && cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
          && !cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
    }
    return false;
  }

  static synchronized boolean open(Context c) {
    try {
      if (wireless(c)) return true;
      if (!allowed(c)) return false;
      Core.prefs(c).edit().putBoolean(OWN, true).commit();
      boolean ok = Settings.Global.putInt(c.getContentResolver(), WIFI, 1);
      if (!ok) restore(c);
      return ok;
    } catch (Exception e) {
      restore(c);
      return false;
    }
  }

  static synchronized void restore(Context c) {
    if (!Core.prefs(c).getBoolean(OWN, false)) return;
    try {
      if (Settings.Global.getInt(c.getContentResolver(), WIFI, 0) == 0
          || Settings.Global.putInt(c.getContentResolver(), WIFI, 0))
        Core.prefs(c).edit().remove(OWN).commit();
    } catch (Exception ignored) {
    }
  }

  static String reason(Throwable e) {
    String label = e.getClass().getSimpleName();
    if (e instanceof TimeoutException) return "未发现本机端口，请确认 Wi-Fi 已受信任";
    if (label.contains("PairingRequired") || label.contains("Authentication")) return "请在手机上重新配对";
    return label;
  }

  // A manual session can operate without WRITE_SECURE_SETTINGS. Never turn on
  // wireless debugging or grant a permission from this path without consent.
  static void manual(Context ctx, boolean requestAuto) {
    Context c = ctx.getApplicationContext();
    if (busy || Pair.waiting || !Core.on(c) || !Core.prefs(c).getBoolean("paired", false)) return;
    if (!wifi(c) || !wireless(c) || !usb(c)) {
      Pair.message(c, "请先连接 Wi-Fi，手动打开 USB 调试和无线调试，再回轻跳重试。", false);
      return;
    }
    busy = true;
    state = requestAuto ? "正在申请自动恢复权限…" : "正在启动本机服务…";
    worker.execute(
        () -> {
          Phone client = null;
          String problem = "";
          try {
            client = new Phone(false);
            if (requestAuto) {
              boolean ok = client.enableRecoveryFromDialog(c);
              if (ok) {
                Core.prefs(c).edit().putBoolean("auto", true).remove("failures").commit();
              } else problem = "系统未授予设置权限，可手动恢复";
            }
            if (Core.send(1) != 1) client.startHelper(c);
          } catch (Exception | LinkageError e) {
            problem = reason(e);
          } finally {
            if (client != null)
              try {
                client.disconnect();
              } catch (Exception ignored) {
              }
          }
          boolean ready = Core.send(1) == 1;
          String detail = problem;
          Core.ui.post(
              () -> {
                busy = false;
                Core.online = ready;
                String result = ready ? "跳过服务在线" : "服务未启动";
                if (requestAuto && enabled(c) && canWrite(c)) result += " · 自动恢复已开启";
                if (!detail.isEmpty()) result += " · " + detail;
                state = result;
                Core.log(c, result);
                if (ready) Core.warn(c);
                String next =
                    !wireless(c)
                        ? ""
                        : ready && !requestAuto && !enabled(c)
                            ? "。返回轻跳可选「开启自动恢复」。设置结束后请关闭无线调试。"
                            : "。设置结束后请关闭手动开启的无线调试。";
                Pair.message(c, result + next, false);
                if (!ready && enabled(c)) Core.probe(c, true);
              });
        });
  }

  static void watchWifi(Context c) {
    if (callback != null) return;
    callback =
        new ConnectivityManager.NetworkCallback() {
          public void onAvailable(Network n) {
            Core.ui.postDelayed(
                () -> {
                  nextTry = 0;
                  Core.probe(c, true);
                },
                1600);
          }
        };
    try {
      c.getSystemService(ConnectivityManager.class)
          .registerNetworkCallback(
              new NetworkRequest.Builder()
                  .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                  .build(),
              callback);
    } catch (Exception e) {
      callback = null;
    }
  }

  static void stopWatching(Context c) {
    if (callback != null) {
      try {
        c.getSystemService(ConnectivityManager.class).unregisterNetworkCallback(callback);
      } catch (Exception ignored) {
      }
      callback = null;
    }
  }

  static void schedule(Context c, long delay) {
    JobScheduler js = c.getSystemService(JobScheduler.class);
    if (js.getPendingJob(JOB) != null) return;
    JobInfo info =
        new JobInfo.Builder(JOB, new ComponentName(c, Recovery.class))
            .setMinimumLatency(delay)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setBackoffCriteria(30000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .build();
    js.schedule(info);
  }

  static void handle(Context c, boolean up, boolean alert) {
    if (!busy && !Pair.waiting) restore(c);
    if (up || !enabled(c)) {
      stopWatching(c);
      nextTry = 0;
      state = "";
      if (!busy && c.getSystemService(JobScheduler.class).getPendingJob(JOB) != null)
        c.getSystemService(JobScheduler.class).cancel(JOB);
      if (up || alert || !Core.on(c)) Core.warn(c);
      return;
    }
    if (!alert || busy || Pair.waiting) return;
    if (!allowed(c)) {
      state = "请确认 USB 调试和系统设置授权";
      Core.warn(c);
      return;
    }
    if (!wifi(c)) {
      state = "等待 Wi-Fi 连接后自动恢复";
      watchWifi(c);
      schedule(c, 30000);
      Core.warn(c);
      return;
    }
    if (SystemClock.elapsedRealtime() < nextTry) return;
    start(c, null);
  }

  static void start(Context c, Runnable done) {
    busy = true;
    state = "正在本机恢复…";
    stopWatching(c);
    worker.execute(
        () -> {
          String error = "";
          Phone client = null;
          try {
            if (Core.send(1) != 1 && enabled(c)) {
              if (!open(c)) throw new SecurityException();
              client = new Phone(false);
              client.startHelper(c);
            }
          } catch (Exception | LinkageError ex) {
            error = reason(ex);
          } finally {
            restore(c);
            if (client != null)
              try {
                client.disconnect();
              } catch (Exception ignored) {
              }
          }
          SystemClock.sleep(1100);
          boolean online = Core.send(1) == 1;
          final String why = error.isEmpty() ? "服务尚未响应" : error;
          Core.ui.post(
              () -> {
                busy = false;
                Core.online = online;
                if (done != null) done.run();
                if (online) {
                  state = "";
                  nextTry = 0;
                  Core.log(c, "已在手机上自动恢复");
                  handle(c, true, false);
                } else if (enabled(c)) {
                  state = why;
                  Core.log(c, "恢复未完成 · " + why);
                  nextTry = SystemClock.elapsedRealtime() + 60000;
                  int failures = Core.prefs(c).getInt("failures", 0) + 1;
                  Core.prefs(c).edit().putInt("failures", failures).apply();
                  if (failures <= 3) schedule(c, 60000L * failures);
                  if (!wifi(c)) watchWifi(c);
                  Core.warn(c);
                }
                if (online) Core.prefs(c).edit().remove("failures").apply();
              });
        });
  }

  public boolean onStartJob(JobParameters p) {
    Context c = getApplicationContext();
    if (!enabled(c) || busy || Pair.waiting || !allowed(c) || Core.online) return false;
    if (!wifi(c)) {
      watchWifi(c);
      return false;
    }
    start(c, () -> jobFinished(p, false));
    return true;
  }

  public boolean onStopJob(JobParameters p) {
    return false;
  }
}
