package local.spotskip;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

public class Link extends ContentProvider {
  private static volatile IBinder main, reserve;
  static final Binder token = new Binder();

  static IBinder get(boolean backup) {
    IBinder b = backup ? reserve : main;
    return b != null && b.isBinderAlive() ? b : null;
  }

  static IBinder active() {
    IBinder a = get(false), b = get(true);
    switch (LocalRoute.choose(a != null, b != null)) {
      case MAIN:
        return a;
      case RESERVE:
        return b;
      default:
        return null;
    }
  }

  static boolean optedIn(Context c) {
    return Core.prefs(c).getBoolean("reserve", false) && Core.prefs(c).getBoolean("auto", false);
  }

  static boolean complete(Context c) {
    return LocalRoute.complete(get(false) != null, get(true) != null, optedIn(c));
  }

  private synchronized void lost(Context c, IBinder who, boolean backup) {
    if ((backup ? reserve : main) != who) return;
    if (backup) reserve = null;
    else main = null;
    if (!backup && get(true) != null && Core.on(c)) Core.log(c, "主服务退出，已切换到本机备用服务");
    Core.probe(c, true);
  }

  public boolean onCreate() {
    return true;
  }

  public synchronized Bundle call(String method, String ignored, Bundle data) {
    if (Binder.getCallingUid() != 2000 || !"attach".equals(method) || data == null) return null;
    Context c = getContext();
    if (c == null
        || data.getInt("owner", -1) != android.os.Process.myUid()
        || data.getInt("protocol") != 2
        || Core.prefs(c).getBoolean("closed", false)) return null;
    IBinder b = data.getBinder("service");
    boolean backup = data.getBoolean("reserve");
    if (backup && !optedIn(c)) return null;
    IBinder current = get(backup);
    if (b == null || current != null && !current.equals(b) || b.equals(get(!backup))) return null;
    if (!b.equals(current)) {
      try {
        b.linkToDeath(() -> Core.ui.post(() -> lost(c, b, backup)), 0);
      } catch (RemoteException e) {
        return null;
      }
      if (backup) reserve = b;
      else main = b;
      Core.probe(c, true);
    }
    Bundle result = new Bundle();
    result.putBinder("token", token);
    return result;
  }

  public String getType(Uri uri) {
    return null;
  }

  public Uri insert(Uri u, ContentValues v) {
    return null;
  }

  public int update(Uri u, ContentValues v, String s, String[] args) {
    return 0;
  }

  public int delete(Uri u, String s, String[] args) {
    return 0;
  }

  public Cursor query(Uri u, String[] p, String s, String[] args, String sort) {
    return null;
  }
}
