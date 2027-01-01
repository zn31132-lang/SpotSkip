package local.spotskip;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

public class Link extends ContentProvider {
  static volatile IBinder current;
  static final Binder token = new Binder();

  public boolean onCreate() {
    return true;
  }

  public synchronized Bundle call(String method, String ignored, Bundle data) {
    if (Binder.getCallingUid() != 2000 || !"attach".equals(method) || data == null) return null;
    IBinder b = data.getBinder("service");
    if (b == null || current != null && current.isBinderAlive() && !current.equals(b)) return null;
    if (!b.equals(current)) {
      try {
        b.linkToDeath(
            () ->
                Core.ui.post(
                    () -> {
                      if (current == b) {
                        current = null;
                        Core.probe(getContext(), true);
                      }
                    }),
            0);
      } catch (RemoteException e) {
        return null;
      }
      current = b;
      Core.probe(getContext(), false);
      Core.ui.postDelayed(
          () -> {
            Context c = getContext();
            if (Core.on(c) && Watch.live == null && Core.granted(c)) {
              try {
                android.service.notification.NotificationListenerService.requestRebind(
                    new ComponentName(c, Watch.class));
              } catch (Exception notAllowed) {
              }
            }
          },
          1200);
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
