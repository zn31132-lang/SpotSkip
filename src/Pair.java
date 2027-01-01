package local.spotskip;

import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.widget.Toast;

public class Pair extends BroadcastReceiver {
  static final int ID = 28;
  static volatile boolean waiting;
  static Runnable expire;

  static void message(Context c, String text, boolean input) {
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    nm.createNotificationChannel(
        new NotificationChannel("pair", "本机配对", NotificationManager.IMPORTANCE_HIGH));
    Notification.Builder b =
        new Notification.Builder(c, "pair")
            .setSmallIcon(R.drawable.icon)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentTitle(input ? "轻跳 · 配对本机" : "轻跳 · 自动恢复")
            .setContentText(text)
            .setStyle(new Notification.BigTextStyle().bigText(text))
            .setOngoing(input)
            .setTimeoutAfter(input ? 180000 : 60000);
    if (input) {
      RemoteInput ri =
          new RemoteInput.Builder("digits").setLabel("六位配对码").setAllowFreeFormInput(true).build();
      PendingIntent pi =
          PendingIntent.getBroadcast(
              c,
              ID,
              new Intent(c, Pair.class).setAction("code"),
              PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
      b.addAction(
          new Notification.Action.Builder(null, "输入配对码", pi)
              .addRemoteInput(ri)
              .setAuthenticationRequired(true)
              .build());
      b.addAction(
          new Notification.Action.Builder(
                  null,
                  "取消",
                  PendingIntent.getBroadcast(
                      c,
                      29,
                      new Intent(c, Pair.class).setAction("cancel"),
                      PendingIntent.FLAG_IMMUTABLE))
              .build());
    } else
      b.setContentIntent(
              PendingIntent.getActivity(
                  c, 0, new Intent(c, Home.class), PendingIntent.FLAG_IMMUTABLE))
          .setAutoCancel(true);
    nm.notify(ID, b.build());
  }

  static void begin(Activity a) {
    Context c = a.getApplicationContext();
    if (!Recovery.wifi(c) || !Recovery.allowed(c)) {
      Toast.makeText(a, "请连接 Wi-Fi，并确认轻跳拥有系统设置授权", Toast.LENGTH_LONG).show();
      return;
    }
    if (Recovery.busy || waiting) return;
    waiting = true;
    if (!Recovery.open(c)) {
      waiting = false;
      Toast.makeText(a, "无法开启无线调试", Toast.LENGTH_LONG).show();
      return;
    }
    expire =
        () -> {
          if (waiting) cancel(c);
        };
    Core.ui.postDelayed(expire, 180000);
    message(c, "在无线调试里点「使用配对码配对设备」，保留弹窗，在这里回复。", true);
    try {
      a.startActivity(new Intent("android.settings.WIRELESS_DEBUGGING_SETTINGS"));
    } catch (Exception e) {
      a.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
    }
  }

  static void cancel(Context c) {
    waiting = false;
    Recovery.restore(c);
    c.getSystemService(NotificationManager.class).cancel(ID);
    if (expire != null) Core.ui.removeCallbacks(expire);
  }

  public void onReceive(Context context, Intent i) {
    Context c = context.getApplicationContext();
    if (!waiting) return;
    if ("cancel".equals(i.getAction())) {
      cancel(c);
      return;
    }
    Bundle input = RemoteInput.getResultsFromIntent(i);
    String code = input == null ? "" : String.valueOf(input.getCharSequence("digits")).trim();
    if (!code.matches("[0-9]{6}")) {
      message(c, "请输入弹窗中的六位数字", true);
      return;
    }
    waiting = false;
    Core.ui.removeCallbacks(expire);
    PendingResult finish = goAsync();
    message(c, "正在验证本机配对…", false);
    Recovery.busy = true;
    Recovery.worker.execute(
        () -> {
          String result;
          try {
            Phone phone = new Phone(true);
            phone.authorize(c, code);
            Core.prefs(c).edit().putBoolean("paired", true).putBoolean("auto", true).commit();
            result = "配对成功，已开启自动恢复";
          } catch (Exception | LinkageError e) {
            result = "配对未完成 · " + Recovery.reason(e);
          } finally {
            Recovery.restore(c);
          }
          final String msg = result;
          Core.ui.post(
              () -> {
                Recovery.busy = false;
                Core.log(c, msg);
                message(c, msg, false);
                Core.probe(c, true);
                finish.finish();
              });
        });
  }
}
