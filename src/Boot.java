package local.spotskip;

import android.content.*;
import android.service.notification.NotificationListenerService;

public class Boot extends BroadcastReceiver {
  public void onReceive(Context c, Intent i) {
    if (Core.on(c)) {
      Core.log(c, Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) ? "开机后检查服务" : "更新后检查服务");
      if (Recovery.enabled(c)) {
        Core.prefs(c).edit().remove("failures").apply();
        Recovery.schedule(c, 12000);
      }
      try {
        NotificationListenerService.requestRebind(new ComponentName(c, Watch.class));
      } catch (Exception ignored) {
      }
      Core.probe(c, true);
    }
  }
}
