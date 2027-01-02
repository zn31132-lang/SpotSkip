package local.spotskip;

import android.content.*;
import android.os.*;
import java.util.concurrent.TimeUnit;

/** User-started, fixed Spotify operations only. No network or general command interface. */
public class Bridge extends Binder {
  private final int owner;
  private final boolean reserve;
  private long next;
  private static final String BROWSER =
      "com.spotify.music/com.spotify.mediabrowserservice.mediabrowserservice.SpotifyMediaBrowserService";

  Bridge(int uid, boolean reserve) {
    owner = uid;
    this.reserve = reserve;
  }

  static boolean run(String... args) {
    try {
      java.lang.Process p = new ProcessBuilder(args).redirectErrorStream(true).start();
      if (!p.waitFor(5, TimeUnit.SECONDS)) {
        p.destroy();
        return false;
      }
      return p.exitValue() == 0;
    } catch (Exception e) {
      return false;
    }
  }

  public synchronized boolean onTransact(int op, Parcel input, Parcel output, int flags) {
    if (Binder.getCallingUid() != owner || output == null) return false;
    int reply = 0;
    long ident = Binder.clearCallingIdentity();
    try {
      if (op == 1) reply = 1;
      if (op == 9) {
        reply = 9;
        new Handler(Looper.getMainLooper()).postDelayed(() -> System.exit(0), 150);
      }
      if (op == 2 && SystemClock.elapsedRealtime() >= next) {
        next = SystemClock.elapsedRealtime() + 15000;
        if (run("/system/bin/am", "force-stop", "--user", "0", "com.spotify.music")) {
          run("/system/bin/cmd", "deviceidle", "tempwhitelist", "-d", "30000", "com.spotify.music");
          if (run(
              "/system/bin/am",
              "startservice",
              "--user",
              "0",
              "-a",
              "android.media.browse.MediaBrowserService",
              "-n",
              BROWSER))
            new Handler(Looper.getMainLooper())
                .postDelayed(
                    () -> run("/system/bin/am", "stopservice", "--user", "0", "-n", BROWSER),
                    14000);
          reply = 2;
        }
      }
      if (op == 3
          && SystemClock.elapsedRealtime() < next
          && run("/system/bin/am", "start", "--user", "0", "-n", "com.spotify.music/.MainActivity"))
        reply = 3;
      output.writeInt(reply);
      return true;
    } finally {
      Binder.restoreCallingIdentity(ident);
    }
  }

  static Bundle connect(Bundle data) throws Exception {
    String authority = "local.spotskip.link";
    Class<?> iam = Class.forName("android.app.IActivityManager");
    Object am = android.app.ActivityManager.class.getMethod("getService").invoke(null);
    IBinder handle = new Binder();
    Object holder =
        iam.getMethod(
                "getContentProviderExternal", String.class, int.class, IBinder.class, String.class)
            .invoke(am, authority, 0, handle, "SpotSkip");
    if (holder == null) throw new IllegalStateException("Provider not available");
    try {
      Object provider = holder.getClass().getField("provider").get(holder);
      Class<?> icp = Class.forName("android.content.IContentProvider");
      AttributionSource src =
          new AttributionSource.Builder(android.os.Process.myUid())
              .setPackageName("com.android.shell")
              .build();
      return (Bundle)
          icp.getMethod(
                  "call",
                  AttributionSource.class,
                  String.class,
                  String.class,
                  String.class,
                  Bundle.class)
              .invoke(provider, src, authority, "attach", null, data);
    } finally {
      iam.getMethod("removeContentProviderExternalAsUser", String.class, IBinder.class, int.class)
          .invoke(am, authority, handle, 0);
    }
  }

  static void attach(Bridge service, int tries) {
    try {
      Bundle data = new Bundle();
      data.putBinder("service", service);
      data.putInt("owner", service.owner);
      data.putInt("protocol", 2);
      data.putBoolean("reserve", service.reserve);
      Bundle res = connect(data);
      if (res == null) {
        System.err.println("attach refused");
        System.exit(1);
        return;
      }
      token = res.getBinder("token");
      token.linkToDeath(
          () -> new Handler(Looper.getMainLooper()).postDelayed(() -> attach(service, 0), 1200), 0);
      System.out.println("ready");
    } catch (Exception e) {
      e.printStackTrace();
      if (tries >= 4) {
        System.exit(2);
        return;
      }
      new Handler(Looper.getMainLooper())
          .postDelayed(
              () -> attach(service, tries + 1), new int[] {1000, 3000, 6000, 12000}[tries]);
    }
  }

  static IBinder token;

  public static void main(String[] args) throws Exception {
    if (android.os.Process.myUid() != 2000) return;
    int uid = Integer.parseInt(args[0]);
    if (uid < 10000 || uid >= 100000) return;
    Looper.prepareMainLooper();
    attach(new Bridge(uid, args.length == 2 && "reserve".equals(args[1])), 0);
    Looper.loop();
  }
}
