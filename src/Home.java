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
  private Button toggle, trial, permission, setup, auto, retry, notify, developer;
  private TextView hint, local;
  private Button reserve;
  private LinearLayout updates;
  private TextView updateInfo;
  private Button updateTab, check, getApk, daily, releaseNotes;

  private void setupUpdates(LinearLayout main) {
    updateTab =
        button(
            main,
            "",
            false,
            v -> {
              updates.setVisibility(
                  updates.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
              renderUpdates();
            });
    updates = card(main);
    updates.setVisibility(View.GONE);
    updateInfo = label(updates, "", 15, white, 0);
    releaseNotes =
        button(
            updates,
            "查看 GitHub 更新说明",
            false,
            v -> {
              String version = Updates.available(this);
              if (version.isEmpty()) return;
              try {
                startActivity(
                    new Intent(
                        Intent.ACTION_VIEW,
                        android.net.Uri.parse(Release.BASE + "tag/v" + version)));
              } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "找不到可用的浏览器", Toast.LENGTH_SHORT).show();
              }
            });
    getApk =
        button(
            updates,
            "",
            true,
            v -> {
              String latest = Updates.available(this);
              if (Updates.ready(this, latest)) Updates.install(this);
              else Updates.download(getApplicationContext(), latest);
              renderUpdates();
            });
    check =
        button(
            updates,
            "立即检查",
            false,
            v -> {
              Updates.check(getApplicationContext(), true, null);
              renderUpdates();
            });
    daily =
        button(
            updates,
            "",
            false,
            v -> {
              boolean enable = !Updates.automatic(this);
              Updates.prefs(this).edit().putBoolean("automatic", enable).apply();
              Updates.schedule(this);
              if (enable) Updates.checkIfDue(this);
              renderUpdates();
            });
    label(updates, "自动检查仅访问 GitHub 正式版信息。点击下载才获取 APK，安装由安卓确认。", 13, dim, 10);
    openUpdates(getIntent());
  }

  private void openUpdates(Intent i) {
    if ("local.spotskip.UPDATE".equals(i.getAction())) {
      updates.setVisibility(View.VISIBLE);
      updates.post(
          () ->
              updates.requestRectangleOnScreen(
                  new Rect(0, 0, updates.getWidth(), updates.getHeight())));
    }
  }

  public void onNewIntent(Intent i) {
    super.onNewIntent(i);
    setIntent(i);
    openUpdates(i);
  }

  private void renderUpdates() {
    String latest = Updates.available(this);
    boolean offered = !latest.isEmpty();
    String title = offered ? "发现新版 " + latest : "版本更新 · " + Updates.version(this);
    updateTab.setText(title + (updates.getVisibility() == View.VISIBLE ? "  ▴" : "  ▾"));
    updateTab.setTextColor(offered ? mint : white);
    if (updates.getVisibility() != View.VISIBLE) return;
    boolean ready = Updates.ready(this, latest);
    String progress = Updates.activity;
    long checked = Updates.prefs(this).getLong("checked", 0);
    String status =
        offered ? (ready ? "已验证安装包与签名" : "可更新至 " + latest) : checked == 0 ? "尚未检查" : "暂无更新";
    if (!Updates.message.isEmpty()) status = Updates.message;
    if (!progress.isEmpty()) status = progress;
    updateInfo.setText(
        "当前版本 "
            + Updates.version(this)
            + " · "
            + status
            + (checked == 0
                ? ""
                : "\n上次检查  " + android.text.format.DateFormat.format("MM/dd HH:mm", checked)));
    check.setEnabled(progress.isEmpty());
    releaseNotes.setVisibility(offered ? View.VISIBLE : View.GONE);
    daily.setText(Updates.automatic(this) ? "每天自动检查 · 已开启" : "每天自动检查 · 已关闭");
    getApk.setVisibility(offered ? View.VISIBLE : View.GONE);
    getApk.setText((ready ? "安装 " : "下载 ") + latest);
    getApk.setEnabled(progress.isEmpty());
  }

  private void setReserve(boolean enable) {
    if (enable && (!Recovery.enabled(this) || !Recovery.allowed(this))) return;
    Core.prefs(this).edit().putBoolean("reserve", enable).apply();
    if (!enable) {
      IBinder old = Link.get(true);
      Core.io.execute(() -> Core.send(old, 9));
    }
    Core.log(this, enable ? "已开启流量备用" : "已关闭流量备用");
    Recovery.nextTry = 0;
    Core.probe(this, true);
    render();
  }

  private void changeReserve() {
    if (Recovery.busy || Pair.waiting) return;
    if (Link.optedIn(this)) {
      setReserve(false);
      return;
    }
    if (!Recovery.allowed(this)) {
      Toast.makeText(this, "请先确认 USB 调试和自动恢复权限", Toast.LENGTH_LONG).show();
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle("开启流量备用？")
        .setMessage(
            "连接可信 Wi-Fi 时，轻跳会通过已有配对多启动一个本机辅助进程。它也拥有较高的 Android 调试权限，会额外占用内存。\n\n"
                + "主进程退出后可用备用服务继续工作，无需 Wi-Fi。两个进程都退出或手机重启后，需要连接可信 Wi-Fi。\n\n"
                + "关闭流量备用可结束备用进程。「关闭辅助服务」会停止两个进程。")
        .setNegativeButton("取消", null)
        .setPositiveButton("确认开启备用", (d, i) -> setReserve(true))
        .show();
  }

  private void notificationAccess() {
    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 0
        && !Core.prefs(this).getBoolean("asked", false)) {
      Core.prefs(this).edit().putBoolean("asked", true).apply();
      requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 28);
    } else
      startActivity(
          new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
              .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
  }

  private void changeAuto() {
    if (Recovery.busy || Pair.waiting) return;
    if (Core.prefs(this).getBoolean("auto", false) && Recovery.canWrite(this)) {
      boolean hadReserve = Link.optedIn(this);
      Core.prefs(this).edit().putBoolean("auto", false).apply();
      if (hadReserve) setReserve(false);
      Core.probe(this, false);
      render();
      return;
    }
    if (!Recovery.usb(this) || (!Recovery.canWrite(this) && !Recovery.wireless(this))) {
      new AlertDialog.Builder(this)
          .setTitle("请先打开调试开关")
          .setMessage("连接可信 Wi-Fi，手动打开 USB 调试和无线调试，无需插线。然后返回这里，再点「开启自动恢复」。")
          .setNegativeButton("取消", null)
          .setPositiveButton("去设置", (d, i) -> Pair.settings(this))
          .show();
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle("允许开机自动恢复？")
        .setMessage(
            "轻跳将通过已配对的本机调试连接申请修改系统安全设置的权限（WRITE_SECURE_SETTINGS）。该权限范围很大，轻跳用它在服务掉线或重启后临时开关无线调试。\n\n"
                + "你也可以只手动恢复。关闭自动恢复不会撤销已授予的系统权限。")
        .setNegativeButton("仅手动恢复", null)
        .setPositiveButton(
            "允许并开启",
            (d, i) -> {
              if (Recovery.canWrite(this)) {
                Core.prefs(this).edit().putBoolean("auto", true).apply();
                Recovery.nextTry = 0;
                Core.probe(this, true);
              } else Recovery.manual(this, true);
            })
        .show();
  }

  private void pair() {
    if (Pair.waiting) {
      Pair.cancel(this);
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle("用这台手机配对")
        .setMessage(
            (Core.prefs(this).getBoolean("paired", false)
                    ? "已保存配对。普通断线请返回，点「用已有配对重连」。仅当系统已忘记轻跳或原配对不可用时，才需要重新输入配对码。\n\n"
                    : "")
                + "配对将授予轻跳本机调试能力，权限较高。请只使用可信 Wi-Fi。\n\n"
                + "1. 在开发者选项里开启 USB 调试和无线调试，无需连接电脑。\n"
                + "2. 点「使用配对码配对设备」，保留弹窗。\n"
                + "3. 下拉通知栏，展开轻跳通知，回复六位数字。\n"
                + "4. 返回轻跳，可另选「开启自动恢复」。")
        .setNegativeButton("取消", null)
        .setPositiveButton("前往配对", (d, i) -> Pair.begin(this))
        .show();
  }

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
    local = label(summary, "", 14, dim, 8);
    setupUpdates(main);
    notify = button(main, "允许发送配对通知", true, v -> notificationAccess());
    permission =
        button(
            main,
            "开启通知读取权限",
            true,
            v -> {
              if (!Core.granted(this)) {
                new AlertDialog.Builder(this)
                    .setTitle("允许读取通知？")
                    .setMessage("系统会允许读取其他应用的通知。轻跳用此权限识别 Spotify 播放状态，不保存歌名或通知内容。请在系统列表中选择轻跳。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton(
                        "打开系统设置",
                        (d, i) ->
                            startActivity(
                                new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
                    .show();
              } else
                NotificationListenerService.requestRebind(new ComponentName(this, Watch.class));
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
              Core.prefs(this).edit().putBoolean("on", enable).remove("closed").apply();
              Core.log(this, enable ? "已开启" : "已暂停");
              if (Watch.live != null) Watch.live.scan();
              Core.probe(this, enable);
              render();
            });
    LinearLayout fix = card(main);
    label(fix, "本机配对与恢复", 17, white, 0);
    hint = label(fix, "", 14, dim, 8);
    auto = button(fix, "开启自动恢复", true, v -> changeAuto());
    reserve = button(fix, "开启流量备用", false, v -> changeReserve());
    retry =
        button(
            fix,
            "用已有配对重连",
            true,
            v -> {
              Recovery.nextTry = 0;
              if (Recovery.enabled(this) && Recovery.allowed(this)) Core.probe(this, true);
              else if (!Recovery.wireless(this) || !Recovery.usb(this)) Pair.settings(this);
              else Recovery.manual(this, false);
            });
    setup = button(fix, "配对本机", false, v -> pair());
    developer = button(fix, "打开开发者选项", false, v -> Pair.settings(this));
    LinearLayout history = card(main);
    label(history, "最近记录", 17, white, 0);
    log = label(history, "", 13, dim, 12);
    label(main, "仅处理本机 Spotify 播放，不保存歌名。测试会重启 Spotify，可能切换曲目。后台恢复失败时会尝试打开 Spotify。", 13, dim, 18);
    label(main, "本机重连可用移动数据。重启后请解锁并连接可信 Wi-Fi，保持 USB 调试开启，无需插线。", 13, dim, 9);
    button(
        main,
        "关闭辅助服务",
        false,
        v -> {
          Core.prefs(this).edit().putBoolean("on", false).putBoolean("closed", true).apply();
          Core.io.execute(
              () -> {
                Core.send(Link.get(true), 9);
                Core.send(Link.get(false), 9);
                Core.probe(this, false);
              });
          Core.log(this, "已请求退出服务");
        });
  }

  private void render() {
    renderUpdates();
    boolean enabled = Core.on(this), granted = Core.granted(this), watching = Watch.live != null;
    boolean ready = enabled && granted && watching && Core.online;
    status.setTextColor(ready ? mint : 0xffffcf86);
    status.setText(
        !enabled
            ? "已暂停"
            : !granted ? "需要通知读取权限" : !watching ? "等待系统连接" : Core.online ? "●  自动跳过已就绪" : "辅助服务离线");
    mode.setText((watching ? "识别已连接" : "识别未连接") + "   /   " + (Core.online ? "跳过服务在线" : "仅尝试普通切歌"));
    boolean paired = Core.prefs(this).getBoolean("paired", false);
    boolean recover = Core.prefs(this).getBoolean("auto", false) && Recovery.canWrite(this);
    boolean notifications = Pair.notifications(this);
    boolean wireless = Recovery.wireless(this);
    boolean standby = Link.optedIn(this);
    boolean hasMain = Link.get(false) != null, hasBackup = Link.get(true) != null;
    local.setVisibility(standby ? View.VISIBLE : View.GONE);
    local.setText(
        !enabled
            ? "流量备用已暂停"
            : hasMain && hasBackup
                ? "流量备用已就绪 · 主服务和备用服务均在线"
                : hasBackup
                    ? "备用服务已接手 · 连接可信 Wi-Fi 后恢复主服务"
                    : hasMain ? "主服务在线 · 等待补充备用服务" : "暂无可用服务 · 请连接可信 Wi-Fi");
    reserve.setVisibility(standby || paired && recover ? View.VISIBLE : View.GONE);
    reserve.setEnabled((enabled || standby) && !Recovery.busy && !Pair.waiting);
    reserve.setText(standby ? "关闭流量备用" : "开启流量备用");
    notify.setVisibility(notifications ? View.GONE : View.VISIBLE);
    hint.setText(
        Pair.waiting
            ? "在配对码弹窗下拉通知栏，把六位数字回复到轻跳通知。"
            : Recovery.busy
                ? Recovery.state
                : !notifications
                    ? "请先允许发送通知，包括「本机配对」通知。"
                    : !paired
                        ? "无需电脑。请先连接可信 Wi-Fi，并在系统中启用开发者选项（通常需连点版本号七次）。"
                        : !Recovery.usb(this)
                            ? "请打开 USB 调试，无需插线。"
                            : recover
                                ? (wireless
                                    ? "已开启自动恢复。请关闭手动打开的无线调试，保留 USB 调试。"
                                    : "断线时优先在本机重连。辅助进程全部退出后，连接可信 Wi-Fi 即可用原配对恢复。")
                                : (wireless
                                    ? "配对成功。可选择开启自动恢复，完成后请关闭无线调试。"
                                    : "需要恢复时手动打开无线调试，再回来点「用已有配对重连」。"));
    setup.setText(Pair.waiting ? "取消配对操作" : (paired ? "重新配对本机" : "首次配对 · 无需电脑"));
    setup.setEnabled(Pair.waiting || (enabled && notifications && !Recovery.busy));
    developer.setVisibility(paired || Pair.waiting ? View.VISIBLE : View.GONE);
    developer.setText(wireless ? "前往关闭无线调试" : "打开开发者选项");
    auto.setVisibility(paired ? View.VISIBLE : View.GONE);
    auto.setText(recover ? "自动恢复已开启 · 点击关闭" : "开启自动恢复");
    auto.setEnabled(enabled && !Recovery.busy && !Pair.waiting);
    retry.setVisibility(!Core.online && enabled && paired ? View.VISIBLE : View.GONE);
    retry.setEnabled(!Pair.waiting && !Recovery.busy);
    retry.setText(!recover && !wireless ? "前往打开无线调试" : "用已有配对重连");
    details.setText(
        !enabled
            ? "暂停期间不处理广告"
            : !granted
                ? "允许读取通知后才能识别广告"
                : !Core.online
                    ? (Recovery.state.isEmpty()
                        ? (paired ? "配对已保存，可在下方重连" : "请在下方完成本机配对")
                        : Recovery.state)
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
    Updates.schedule(this);
    Updates.checkIfDue(this);
    tick = 1;
    Core.probe(this, true);
    update.run();
  }

  public void onPause() {
    Core.ui.removeCallbacks(update);
    super.onPause();
  }
}
