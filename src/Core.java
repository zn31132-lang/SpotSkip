package local.spotskip;

import android.app.*;
import android.content.*;
import android.os.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

final class Core {
  static final Handler ui = new Handler(Looper.getMainLooper());
  static final ExecutorService io = Executors.newSingleThreadExecutor();
  static volatile boolean online;
  static volatile String note = "正在连接";

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("prefs", 0);
  }

  static boolean on(Context c) {
    return prefs(c).getBoolean("on", true);
  }

  static boolean granted(Context c) {
    return c.getSystemService(NotificationManager.class)
        .isNotificationListenerAccessGranted(new ComponentName(c, Watch.class));
  }

  static void log(Context c, String msg) {
    String time = new SimpleDateFormat("MM/dd  HH:mm:ss", Locale.CHINA).format(new Date());
    String all = time + "   " + msg + "\n" + prefs(c).getString("log", "");
    prefs(c).edit().putString("log", all.substring(0, Math.min(1150, all.length()))).apply();
  }

  static int send(int op) {
    IBinder first = Link.active();
    int result = send(first, op);
    // Never replay a Spotify action whose reply may have been lost.
    if (op == 1 && result < 0 && Link.active() != first) return send(Link.active(), op);
    return result;
  }

  static int send(IBinder b, int op) {
    if (b == null) return -1;
    Parcel in = Parcel.obtain(), out = Parcel.obtain();
    try {
      if (!b.transact(op, in, out, 0)) return -1;
      return out.readInt();
    } catch (Exception e) {
      return -1;
    } finally {
      in.recycle();
      out.recycle();
    }
  }

  static void warn(Context c) {
    NotificationManager n = c.getSystemService(NotificationManager.class);
    if (!on(c) || online || !prefs(c).getBoolean("paired", false)) {
      n.cancel(15);
      return;
    }
    n.createNotificationChannel(
        new NotificationChannel("help", "服务提醒", NotificationManager.IMPORTANCE_DEFAULT));
    PendingIntent pi =
        PendingIntent.getActivity(c, 0, new Intent(c, Home.class), PendingIntent.FLAG_IMMUTABLE);
    n.notify(
        15,
        new Notification.Builder(c, "help")
            .setSmallIcon(R.drawable.icon)
            .setContentTitle("轻跳需要重新连接")
            .setContentText(Recovery.enabled(c) ? Recovery.state : "请打开无线调试，回轻跳点「用已有配对重连」。")
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build());
  }

  static void probe(Context ctx, boolean alert) {
    Context c = ctx.getApplicationContext();
    if (alert) ui.post(() -> Watch.ensureConnected(c));
    io.execute(
        () -> {
          boolean up = send(1) == 1;
          ui.post(
              () -> {
                if (up != online) {
                  online = up;
                  log(c, up ? "跳过服务已连接" : "跳过服务已断开");
                }
                Recovery.handle(c, up, alert);
              });
        });
  }
}
