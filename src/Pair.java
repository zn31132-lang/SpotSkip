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
            .setContentTitle(input ? "轻跳 · 配对本机" : "轻跳 · 本机设置")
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

  static void settings(Activity a) {
    try {
      a.startActivity(new Intent("android.settings.WIRELESS_DEBUGGING_SETTINGS"));
    } catch (Exception e) {
      try {
        a.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
      } catch (Exception missing) {
        a.startActivity(new Intent(Settings.ACTION_SETTINGS));
      }
    }
  }

  static boolean notifications(Context c) {
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    NotificationChannel channel = nm.getNotificationChannel("pair");
    return nm.areNotificationsEnabled()
        && (channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE);
  }

  static void begin(Activity a) {
    Context c = a.getApplicationContext();
    if (!Recovery.wifi(c) || !notifications(c)) {
      Toast.makeText(a, "请先连接可信 Wi-Fi，并允许轻跳发送通知", Toast.LENGTH_LONG).show();
      return;
    }
    if (Recovery.busy || waiting) return;
    if (android.os.Process.myUid() >= 100000) {
      Toast.makeText(a, "请切换至手机主用户", Toast.LENGTH_LONG).show();
      return;
    }
    waiting = true;
    expire =
        () -> {
          if (waiting) cancel(c);
        };
    Core.ui.postDelayed(expire, 180000);
    message(c, "打开 USB 调试和无线调试，点「使用配对码配对设备」。保留弹窗，在这里回复。", true);
    settings(a);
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
    if (!"code".equals(i.getAction())) return;
    if (!Recovery.usb(c) || !Recovery.wireless(c)) {
      message(c, "请开启 USB 调试和无线调试，再重新获取配对码。无需插线。", true);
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
    Recovery.state = "正在验证本机配对…";
    Recovery.worker.execute(
        () -> {
          String result;
          boolean success = false;
          try {
            Phone phone = new Phone(true);
            phone.authorize(c, code);
            Core.prefs(c).edit().putBoolean("paired", true).remove("failures").commit();
            success = true;
            result = "配对成功 · 返回轻跳选择是否开启自动恢复";
          } catch (Exception | LinkageError e) {
            result = "配对未完成 · " + Recovery.reason(e);
          } finally {
            Recovery.restore(c);
          }
          final String msg = result;
          final boolean paired = success;
          Core.ui.post(
              () -> {
                Recovery.busy = false;
                Core.log(c, msg);
                message(c, msg, false);
                if (paired && Core.on(c)) Recovery.manual(c, false);
                else Core.probe(c, false);
                finish.finish();
              });
        });
  }
}
