package local.spotskip;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.os.*;
import android.service.notification.*;
import android.view.KeyEvent;
import java.util.List;

public class Watch extends NotificationListenerService {
  static volatile Watch live;
  private static Runnable reconnect;

  // The Android notification service can reconnect without Wi-Fi or ADB.
  // Coalesce lifecycle events and give the OS time to complete each bind.
  static void ensureConnected(Context context) {
    Context c = context.getApplicationContext();
    if (reconnect != null || live != null || !Core.on(c) || !Core.granted(c)) return;
    reconnect =
        new Runnable() {
          int attempts;

          public void run() {
            if (this != reconnect) return;
            if (live != null || !Core.on(c) || !Core.granted(c) || attempts >= 5) {
              reconnect = null;
              return;
            }
            try {
              requestRebind(new ComponentName(c, Watch.class));
            } catch (RuntimeException ignored) {
              // A system service may not be available yet during startup.
            }
            Core.ui.postDelayed(this, RetryDelay.millis(++attempts));
          }
        };
    Core.ui.postDelayed(reconnect, 500);
  }

  private MediaSessionManager manager;
  private MediaController player;
  private android.media.browse.MediaBrowser browser;

  private void detachBrowser() {
    if (browser != null) {
      try {
        browser.disconnect();
      } catch (Exception ignored) {
      }
      browser = null;
    }
  }

  private void connectPlayer(int token) {
    if (!busy || token != generation || playing() || !Core.on(this)) return;
    try {
      browser =
          new android.media.browse.MediaBrowser(
              this,
              new ComponentName(
                  Detect.PLAYER,
                  "com.spotify.mediabrowserservice.mediabrowserservice.SpotifyMediaBrowserService"),
              new android.media.browse.MediaBrowser.ConnectionCallback() {
                public void onConnected() {
                  if (!busy || token != generation || browser == null || !Core.on(Watch.this))
                    return;
                  try {
                    MediaController target =
                        new MediaController(Watch.this, browser.getSessionToken());
                    MediaController.PlaybackInfo info = target.getPlaybackInfo();
                    if (info != null
                        && info.getPlaybackType()
                            == MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL
                        && state(target) != PlaybackState.STATE_PLAYING)
                      target.getTransportControls().play();
                  } catch (Exception ignored) {
                  }
                }
              },
              null);
      browser.connect();
    } catch (Exception ignored) {
    }
  }

  private long lastCheck = -60000, lastPlay = -1000, start;
  private boolean busy, test, foreground;
  private int generation;
  private final Handler h = new Handler(Looper.getMainLooper());
  private final MediaSessionManager.OnActiveSessionsChangedListener sessions = this::choose;
  private final MediaController.Callback listener =
      new MediaController.Callback() {
        public void onMetadataChanged(MediaMetadata m) {
          evaluate();
        }

        public void onPlaybackStateChanged(PlaybackState s) {
          evaluate();
        }

        public void onAudioInfoChanged(MediaController.PlaybackInfo p) {
          evaluate();
        }

        public void onSessionDestroyed() {
          h.postDelayed(Watch.this::scan, 150);
        }
      };

  public void onListenerConnected() {
    if (reconnect != null) Core.ui.removeCallbacks(reconnect);
    reconnect = null;
    live = this;
    manager = getSystemService(MediaSessionManager.class);
    try {
      manager.removeOnActiveSessionsChangedListener(sessions);
      manager.addOnActiveSessionsChangedListener(sessions, new ComponentName(this, Watch.class), h);
      scan();
      Core.probe(this, true);
    } catch (SecurityException ex) {
      Core.note = "请重新授权通知读取";
    }
  }

  public void onListenerDisconnected() {
    release();
    ensureConnected(this);
  }

  public void onDestroy() {
    release();
    ensureConnected(this);
    super.onDestroy();
  }

  private void release() {
    detachBrowser();
    if (live == this) live = null;
    if (manager != null) manager.removeOnActiveSessionsChangedListener(sessions);
    if (player != null) player.unregisterCallback(listener);
    player = null;
    h.removeCallbacksAndMessages(null);
    busy = false;
    generation++;
  }

  public void onNotificationPosted(StatusBarNotification n) {
    if (Detect.PLAYER.equals(n.getPackageName()) && Core.on(this)) scan();
  }

  void scan() {
    if (live != this || manager == null) return;
    try {
      choose(manager.getActiveSessions(new ComponentName(this, Watch.class)));
    } catch (SecurityException e) {
      Core.note = "请重新授权通知读取";
    }
  }

  private void choose(List<MediaController> list) {
    MediaController selected = null;
    if (list != null)
      for (MediaController m : list)
        if (Detect.PLAYER.equals(m.getPackageName())) {
          selected = m;
          if (state(m) == PlaybackState.STATE_PLAYING) break;
        }
    if (player == null
        || selected == null
        || !player.getSessionToken().equals(selected.getSessionToken())) {
      if (player != null) player.unregisterCallback(listener);
      player = selected;
      if (player != null) player.registerCallback(listener, h);
    }
    evaluate();
  }

  private static int state(MediaController m) {
    PlaybackState p = m == null ? null : m.getPlaybackState();
    return p == null ? 0 : p.getState();
  }

  private boolean local() {
    MediaController.PlaybackInfo info = player == null ? null : player.getPlaybackInfo();
    return info != null
        && info.getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL;
  }

  boolean playing() {
    return local() && state(player) == PlaybackState.STATE_PLAYING;
  }

  private boolean ad() {
    MediaMetadata m = player == null ? null : player.getMetadata();
    return m != null
        && Detect.has(
            m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID),
            m.getLong("android.media.metadata.ADVERTISEMENT"),
            m.getString(MediaMetadata.METADATA_KEY_TITLE),
            m.getString(MediaMetadata.METADATA_KEY_ARTIST));
  }

  private boolean music() {
    MediaMetadata m = player == null ? null : player.getMetadata();
    return playing()
        && m != null
        && !ad()
        && (m.getString(MediaMetadata.METADATA_KEY_TITLE) != null
            || m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID) != null);
  }

  private final Runnable confirm =
      () -> {
        if (playing() && ad() && !busy && Core.on(this)) begin(false);
      };

  void evaluate() {
    if (!Core.on(this)) {
      Core.note = "已暂停";
      return;
    }
    if (busy) {
      Core.note = "正在恢复播放…";
      return;
    }
    Core.note =
        player == null
            ? "等待 Spotify 播放"
            : !local() ? "其他设备播放，不干预" : !playing() ? "等待本机播放" : ad() ? "已识别广告" : "本机播放中";
    if (!playing()) return;
    long now = SystemClock.elapsedRealtime();
    if (now - lastCheck > 60000) {
      Core.probe(this, true);
      lastCheck = now;
    }
    if (ad() && !h.hasCallbacks(confirm)) h.postDelayed(confirm, 160);
  }

  void begin(boolean simulation) {
    if (!Core.on(this) || busy || !playing() || (!simulation && !ad())) return;
    long now = System.currentTimeMillis(), last = Core.prefs(this).getLong("last", 0);
    if (now >= last && now - last < 45000) {
      if (simulation) Core.log(this, "请间隔 45 秒再测试");
      return;
    }
    if (getSystemService(AudioManager.class).getMode() != AudioManager.MODE_NORMAL) {
      Core.log(this, "通话中，已跳过操作");
      return;
    }
    Core.prefs(this).edit().putLong("last", now).apply();
    busy = true;
    test = simulation;
    start = SystemClock.elapsedRealtime();
    foreground = false;
    lastPlay = -1000;
    final int token = ++generation;
    Core.log(this, test ? "开始模拟广告中断" : "识别到广告");
    Core.note = "正在恢复播放…";
    Core.io.execute(
        () -> {
          int reply = Core.send(2);
          h.post(
              () -> {
                if (token != generation || live != this) return;
                if (reply != 2) {
                  if (reply == -1) {
                    Core.online = false;
                    Core.warn(this);
                  }
                  if (!simulation
                      && playing()
                      && ad()
                      && (player.getPlaybackState().getActions()
                              & PlaybackState.ACTION_SKIP_TO_NEXT)
                          != 0) {
                    player.getTransportControls().skipToNext();
                    h.postDelayed(
                        () -> {
                          if (token == generation) finish(music(), "普通切歌未成功");
                        },
                        2800);
                  } else finish(false, "跳过服务尚未就绪");
                  return;
                }
                Core.online = true;
                try {
                  ComponentName receiver =
                      new ComponentName(
                          Detect.PLAYER,
                          "com.spotify.mediasession.mediasession.receiver.MediaButtonReceiver");
                  for (int action : new int[] {KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                    Intent in =
                        new Intent(Intent.ACTION_MEDIA_BUTTON)
                            .setComponent(receiver)
                            .addFlags(
                                Intent.FLAG_INCLUDE_STOPPED_PACKAGES
                                    | Intent.FLAG_RECEIVER_FOREGROUND)
                            .putExtra(
                                Intent.EXTRA_KEY_EVENT,
                                new KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY));
                    sendBroadcast(in);
                  }
                } catch (Exception e) {
                  Core.log(this, "无法发送播放键，等待备用启动");
                }
                h.postDelayed(() -> connectPlayer(token), 320);
                h.postDelayed(this::check, 500);
              });
        });
  }

  private void check() {
    if (live != this || !busy) return;
    scan();
    long age = SystemClock.elapsedRealtime() - start;
    if (music()) {
      finish(true, "");
      return;
    }
    if (!Core.on(this)
        || getSystemService(AudioManager.class).getMode() != AudioManager.MODE_NORMAL) {
      finish(false, "恢复中断");
      return;
    }
    if (age > 13500) {
      finish(false, "播放未恢复，请手动打开 Spotify");
      return;
    }
    if (local() && state(player) == PlaybackState.STATE_PAUSED && age - lastPlay >= 1250) {
      lastPlay = age;
      player.getTransportControls().play();
    }
    if (age > 3600
        && !foreground
        && (player == null
            || state(player) == PlaybackState.STATE_NONE
            || state(player) == PlaybackState.STATE_STOPPED)) {
      foreground = true;
      Core.log(this, "后台启动无响应，尝试打开 Spotify");
      Core.io.execute(() -> Core.send(3));
    }
    h.postDelayed(this::check, 420);
  }

  private void finish(boolean ok, String reason) {
    detachBrowser();
    busy = false;
    if (ok && !test)
      Core.prefs(this).edit().putInt("count", Core.prefs(this).getInt("count", 0) + 1).apply();
    Core.log(
        this,
        ok
            ? (test ? "测试恢复" : "已恢复播放")
                + " · "
                + String.format(
                    java.util.Locale.ROOT,
                    "%.1f 秒",
                    (SystemClock.elapsedRealtime() - start) / 1000.0)
            : reason);
    evaluate();
  }
}
