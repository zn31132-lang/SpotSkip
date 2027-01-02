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
  static Runnable retry;
  static long lastRecovery;
  static int rapidDrops;
  static ConnectivityManager.NetworkCallback callback;
  private static final long LOCAL_UNTIL = SystemClock.elapsedRealtime() + 2400;
  private static Runnable localCheck;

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

  static boolean needsPairing(Throwable e) {
    return e instanceof Phone.MissingKey
        || e.getClass().getSimpleName().equals("AdbPairingRequiredException");
  }

  static String reason(Throwable e) {
    if (e instanceof Phone.StartTimeout) return "本机调试已连接，辅助服务启动超时";
    if (e instanceof TimeoutException) return "未发现本机端口，请确认 Wi-Fi 已受信任";
    if (needsPairing(e)) return "请在无线调试中检查轻跳的配对，若已被移除请重新配对";
    if (e instanceof java.io.IOException) return "本机调试连接暂时不可用";
    if (e instanceof SecurityException) return "请检查系统调试和安全设置权限";
    return e.getClass().getSimpleName();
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
            if (!Link.complete(c)) client.startHelper(c);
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
                if (!Link.complete(c) && enabled(c)) Core.probe(c, true);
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
            .setRequiredNetwork(
                new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build())
            .setBackoffCriteria(30000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .build();
    js.schedule(info);
  }

  static void cancelRetry(Context c) {
    if (retry != null) Core.ui.removeCallbacks(retry);
    retry = null;
    nextTry = 0;
    c.getSystemService(JobScheduler.class).cancel(JOB);
  }

  // The handler handles short interruptions while the listener is alive.
  // The Wi-Fi constrained job can run even after the app process has exited.
  static void retryLater(Context c, int failures, boolean fromJob) {
    long delay = RetryDelay.millis(failures);
    nextTry = SystemClock.elapsedRealtime() + delay;
    if (retry != null) Core.ui.removeCallbacks(retry);
    retry = () -> Core.probe(c, true);
    Core.ui.postDelayed(retry, delay);
    if (!fromJob) schedule(c, Math.max(delay, 30000));
    if (!wifi(c)) watchWifi(c);
  }

  static void handle(Context c, boolean up, boolean alert) {
    if (!busy && !Pair.waiting) restore(c);
    if (alert
        && !busy
        && !Pair.waiting
        && enabled(c)
        && !Link.complete(c)
        && SystemClock.elapsedRealtime() < LOCAL_UNTIL) {
      state = "正在恢复本机连接…";
      if (localCheck == null) {
        localCheck = () -> Core.probe(c, true);
        Core.ui.postDelayed(localCheck, LOCAL_UNTIL - SystemClock.elapsedRealtime());
      }
      return;
    }
    if (up) Core.warn(c);
    if ((up && Link.complete(c)) || !enabled(c)) {
      stopWatching(c);
      if (!busy) {
        cancelRetry(c);
        state = "";
        if (Core.prefs(c).contains("failures")) Core.prefs(c).edit().remove("failures").apply();
      }
      if (!up && (alert || !Core.on(c))) Core.warn(c);
      return;
    }
    if (!alert || busy || Pair.waiting) return;
    if (!allowed(c)) {
      cancelRetry(c);
      state = "请确认 USB 调试和系统设置授权";
      Core.warn(c);
      return;
    }
    if (!wifi(c)) {
      state = up ? "本机服务可用，连接可信 Wi-Fi 后补齐备用" : "等待可信 Wi-Fi 启动辅助服务，无需重新配对";
      watchWifi(c);
      schedule(c, 30000);
      Core.warn(c);
      return;
    }
    long now = SystemClock.elapsedRealtime();
    if (now < nextTry) return;
    if (lastRecovery != 0 && now - lastRecovery < 30000) {
      lastRecovery = 0;
      state = "服务短时间内再次断开，将自动重连";
      retryLater(c, ++rapidDrops, false);
      return;
    }
    start(c, null);
  }

  static void start(Context c, java.util.function.Consumer<Boolean> done) {
    busy = true;
    state = "正在本机恢复…";
    stopWatching(c);
    worker.execute(
        () -> {
          String error = "";
          boolean rejected = false;
          Phone client = null;
          try {
            if (!Link.complete(c) && enabled(c)) {
              if (!wifi(c)) throw new java.io.IOException();
              if (!open(c)) throw new SecurityException();
              client = new Phone(false);
              client.startHelper(c);
            }
          } catch (Exception | LinkageError ex) {
            error = reason(ex);
            rejected = needsPairing(ex);
          } finally {
            if (client != null)
              try {
                client.disconnect();
              } catch (Exception ignored) {
              }
            restore(c);
          }
          SystemClock.sleep(1100);
          boolean online = Core.send(1) == 1;
          final String why = error.isEmpty() ? "服务尚未响应" : error;
          final boolean authFailed = rejected;
          Core.ui.post(
              () -> {
                busy = false;
                Core.online = online && Link.active() != null;
                boolean ready = Core.online && Link.complete(c);
                boolean again = !ready && enabled(c) && allowed(c) && !authFailed;
                if (done != null) done.accept(again);
                if (ready) {
                  long now = SystemClock.elapsedRealtime();
                  if (lastRecovery != 0 && now - lastRecovery >= 30000) rapidDrops = 0;
                  lastRecovery = now;
                  state = "";
                  nextTry = 0;
                  Core.log(c, Link.optedIn(c) ? "主服务和备用服务已就绪" : "已用原配对自动恢复");
                  handle(c, true, false);
                } else if (enabled(c)) {
                  state = why + (again ? " · 将自动重试" : "");
                  Core.log(c, "恢复未完成 · " + why);
                  if (again) {
                    int failures = Core.prefs(c).getInt("failures", 0) + 1;
                    Core.prefs(c).edit().putInt("failures", failures).apply();
                    retryLater(c, failures, done != null);
                  } else {
                    cancelRetry(c);
                    nextTry = Long.MAX_VALUE;
                  }
                  Core.warn(c);
                }
              });
        });
  }

  public boolean onStartJob(JobParameters p) {
    Context c = getApplicationContext();
    if (!enabled(c) || Pair.waiting || !allowed(c) || Link.complete(c)) return false;
    if (busy || !wifi(c) || SystemClock.elapsedRealtime() < nextTry) {
      if (!wifi(c)) watchWifi(c);
      Core.ui.post(() -> jobFinished(p, true));
      return true;
    }
    start(c, again -> jobFinished(p, again));
    return true;
  }

  public boolean onStopJob(JobParameters p) {
    return enabled(this) && !Link.complete(this) && allowed(this);
  }
}
