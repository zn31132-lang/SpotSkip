package local.spotskip;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.view.*;
import android.widget.*;

public class Home extends Activity {
  private final int mint = 0xff81edc0, white = 0xffedf6f5, dim = 0xffa8bbc1, panel = 0xff18282f;
  private TextView status, mode, details, total, log;
  private Button toggle, trial, permission, setup, auto, retry;

  private int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  private GradientDrawable bg(int color, int r) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(r));
    return d;
  }

  private <T extends View> T add(LinearLayout root, T v, int gap) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.topMargin = dp(gap);
    root.addView(v, p);
    return v;
  }

  private TextView label(LinearLayout p, String s, int size, int color, int gap) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextColor(color);
    t.setTextSize(size);
    t.setLineSpacing(dp(2), 1);
    return add(p, t, gap);
  }

  private Button button(LinearLayout p, String s, boolean active, View.OnClickListener l) {
    Button b = new Button(this);
    b.setText(s);
    b.setTextSize(16);
    b.setTextColor(active ? 0xff103128 : white);
    b.setBackground(bg(active ? mint : 0xff243a43, 16));
    b.setMinHeight(dp(52));
    b.setOnClickListener(l);
    return add(p, b, 11);
  }

  private LinearLayout card(LinearLayout p) {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    c.setBackground(bg(panel, 22));
    c.setPadding(dp(19), dp(18), dp(19), dp(18));
    return add(p, c, 16);
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    ScrollView sv = new ScrollView(this);
    LinearLayout main = new LinearLayout(this);
    main.setOrientation(LinearLayout.VERTICAL);
    main.setPadding(dp(20), dp(12), dp(20), dp(36));
    sv.addView(main);
    sv.setOnApplyWindowInsetsListener(
        (v, w) -> {
          v.setPadding(0, w.getSystemWindowInsetTop(), 0, w.getSystemWindowInsetBottom());
          return w;
        });
    setContentView(sv);
    TextView title = label(main, "轻跳", 31, white, 12);
    title.setTypeface(Typeface.DEFAULT_BOLD);
    label(main, "Spotify  /  本机播放助手", 14, dim, 2);
    LinearLayout summary = card(main);
    status = label(summary, "检测中", 23, mint, 0);
    status.setTypeface(Typeface.DEFAULT_BOLD);
    mode = label(summary, "", 15, white, 9);
    details = label(summary, "", 14, dim, 7);
    total = label(summary, "", 14, mint, 14);
    permission =
        button(
            main,
            "开启通知读取权限",
            true,
            v -> {
              if (!Core.granted(this))
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
              else NotificationListenerService.requestRebind(new ComponentName(this, Watch.class));
            });
    trial =
        button(
            main,
            "测试跳过",
            true,
            v -> {
              Watch w = Watch.live;
              if (w == null || !w.playing()) {
                Toast.makeText(this, "请先在这台手机上播放 Spotify", Toast.LENGTH_LONG).show();
                return;
              }
              w.begin(true);
            });
    toggle =
        button(
            main,
            "暂停自动跳过",
            false,
            v -> {
              boolean enable = !Core.on(this);
              Core.prefs(this).edit().putBoolean("on", enable).apply();
              Core.log(this, enable ? "已开启" : "已暂停");
              if (Watch.live != null) Watch.live.scan();
              Core.probe(this, enable);
              render();
            });
    LinearLayout fix = card(main);
    label(fix, "开机自动恢复", 17, white, 0);
    label(fix, "首次解锁并连上受信任的 Wi-Fi 后，轻跳会临时开启无线调试，连接本机并恢复服务。请保持 USB 调试开启。", 14, dim, 8);
    setup = button(fix, "配对本机", true, v -> Pair.begin(this));
    auto =
        button(
            fix,
            "暂停开机恢复",
            false,
            v -> {
              Core.prefs(this)
                  .edit()
                  .putBoolean("auto", !Core.prefs(this).getBoolean("auto", false))
                  .apply();
              Recovery.nextTry = 0;
              Core.probe(this, true);
              render();
            });
    retry =
        button(
            fix,
            "立即恢复",
            false,
            v -> {
              Recovery.nextTry = 0;
              Core.probe(this, true);
            });
    LinearLayout history = card(main);
    label(history, "最近记录", 17, white, 0);
    log = label(history, "", 13, dim, 12);
    label(main, "仅处理本机 Spotify 播放，不保存歌名。测试会重启 Spotify，可能切换曲目。后台恢复失败时会尝试打开 Spotify。", 13, dim, 18);
    label(main, "轻跳 1.1  /  无法配对时仍可在电脑上运行「恢复轻跳」。", 13, dim, 9);
    button(
        main,
        "关闭辅助服务",
        false,
        v -> {
          Core.prefs(this).edit().putBoolean("on", false).apply();
          Core.io.execute(
              () -> {
                Core.send(9);
                Core.probe(this, false);
              });
          Core.log(this, "已请求退出服务");
        });
  }

  private void render() {
    boolean enabled = Core.on(this), granted = Core.granted(this), watching = Watch.live != null;
    boolean ready = enabled && granted && watching && Core.online;
    status.setTextColor(ready ? mint : 0xffffcf86);
    status.setText(
        !enabled
            ? "已暂停"
            : !granted ? "需要通知读取权限" : !watching ? "等待系统连接" : Core.online ? "●  自动跳过已就绪" : "辅助服务离线");
    mode.setText((watching ? "识别已连接" : "识别未连接") + "   /   " + (Core.online ? "跳过服务在线" : "仅尝试普通切歌"));
    boolean paired = Core.prefs(this).getBoolean("paired", false);
    boolean recover = Core.prefs(this).getBoolean("auto", false);
    setup.setText(Pair.waiting ? "请在通知里输入配对码" : (paired ? "重新配对本机" : "首次配对并开启"));
    auto.setVisibility(paired ? View.VISIBLE : View.GONE);
    auto.setText(recover ? "自动恢复已开启 · 点击关闭" : "开启自动恢复");
    retry.setVisibility(!Core.online && Recovery.enabled(this) ? View.VISIBLE : View.GONE);
    details.setText(
        !enabled
            ? "暂停期间不处理广告"
            : !granted
                ? "允许读取通知后才能识别广告"
                : !Core.online
                    ? (Recovery.enabled(this) ? Recovery.state : "请配对本机，或用电脑恢复")
                    : Core.note);
    total.setText("广告后恢复播放   " + Core.prefs(this).getInt("count", 0) + " 次");
    permission.setVisibility(granted && watching ? View.GONE : View.VISIBLE);
    permission.setText(granted ? "重新连接识别服务" : "开启通知读取权限");
    trial.setVisibility(ready ? View.VISIBLE : View.GONE);
    toggle.setText(enabled ? "暂停自动跳过" : "开启自动跳过");
    log.setText(Core.prefs(this).getString("log", "暂无记录").trim());
  }

  private int tick;
  private final Runnable update =
      new Runnable() {
        public void run() {
          if (tick++ % 6 == 0) Core.probe(Home.this, false);
          render();
          Core.ui.postDelayed(this, 700);
        }
      };

  public void onResume() {
    super.onResume();
    tick = 1;
    Core.probe(this, true);
    update.run();
  }

  public void onPause() {
    Core.ui.removeCallbacks(update);
    super.onPause();
  }
}
