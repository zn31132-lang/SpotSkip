package local.spotskip;

import android.content.*;

public class Boot extends BroadcastReceiver {
  public void onReceive(Context c, Intent i) {
    Updates.schedule(c);
    if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) Updates.installed(c);
    if (Core.on(c)) {
      Core.log(c, Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) ? "开机后检查服务" : "更新后检查服务");
      if (Recovery.enabled(c)) {
        Core.prefs(c).edit().remove("failures").apply();
        Recovery.schedule(c, 12000);
      }
      Core.probe(c, true);
    }
  }
}
