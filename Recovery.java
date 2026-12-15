package local.s55.dim;

import android.app.NotificationManager;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.util.Log;

public class Recovery extends NotificationListenerService {
  static final String KEY = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("recovery", MODE_PRIVATE);
  }

  static boolean allowed(Context c) {
    return c.getSystemService(NotificationManager.class)
        .isNotificationListenerAccessGranted(new ComponentName(c, Recovery.class));
  }

  static boolean enabled(Context c) {
    return prefs(c).getBoolean("enabled", true);
  }

  static boolean contains(Context c, String list) {
    if (list == null) return false;
    ComponentName dim = new ComponentName(c, Dim.class);
    for (String part : list.split(":"))
      if (dim.equals(ComponentName.unflattenFromString(part))) return true;
    return false;
  }

  static String services(Context c) {
    return Settings.Secure.getString(c.getContentResolver(), KEY);
  }

  final Handler handler = new Handler(Looper.getMainLooper());
  boolean connected;

  void note(String msg) {
    Log.w("S55Recovery", msg);
    prefs(this).edit().putString("last", msg).putLong("when", System.currentTimeMillis()).apply();
  }

  boolean awake() {
    return getSystemService(PowerManager.class).isInteractive();
  }

  static void remember(Context c) {
    prefs(c)
        .edit()
        .putInt("activePid", android.os.Process.myPid())
        .putInt(
            "boot", Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, -1))
        .putLong("sleepBase", SystemClock.elapsedRealtime() - SystemClock.uptimeMillis())
        .putLong("since", System.currentTimeMillis())
        .commit();
  }

  boolean stoppedDuringSleep(SharedPreferences p) {
    int pid = p.getInt("activePid", -1);
    if (Build.VERSION.SDK_INT < 30 || pid <= 0 || pid == android.os.Process.myPid()) return false;
    if (SystemClock.elapsedRealtime()
            - SystemClock.uptimeMillis()
            - p.getLong("sleepBase", Long.MAX_VALUE)
        < 1000) return false;
    try {
      for (android.app.ApplicationExitInfo x :
          getSystemService(android.app.ActivityManager.class)
              .getHistoricalProcessExitReasons(getPackageName(), pid, 1)) {
        String desc = x.getDescription();
        return x.getReason() == android.app.ApplicationExitInfo.REASON_USER_REQUESTED
            && x.getTimestamp() >= p.getLong("since", Long.MAX_VALUE)
            && desc != null
            && desc.startsWith("stop " + getPackageName() + " due to from pid ");
      }
    } catch (RuntimeException ex) {
      note("无法核对上次待机");
    }
    return false;
  }

  // Both services run in the same process on the main looper.
  void verifyBinding() {
    if (!connected || !enabled(this) || !allowed(this) || !awake()) return;
    if (Dim.bound) {
      note("快捷键已连接");
      return;
    }
    String list = services(this);
    if (!contains(this, list)) return;
    java.util.ArrayList<String> keep = new java.util.ArrayList<>();
    for (String part : list.split(":"))
      if (!contains(this, part) && !part.isEmpty()) keep.add(part);
    if (keep.isEmpty()) {
      note("未重试，避免关闭系统无障碍");
      return;
    }
    String others = String.join(":", keep);
    try {
      if (!list.equals(services(this))
          || !Settings.Secure.putString(getContentResolver(), KEY, others)) return;
      handler.postDelayed(
          () -> {
            if (!connected || !enabled(this) || !allowed(this) || !others.equals(services(this)))
              return;
            try {
              Settings.Secure.putString(getContentResolver(), KEY, list);
              handler.postDelayed(() -> note(Dim.bound ? "重新绑定成功" : "未连接，请手动检查"), 2500);
            } catch (SecurityException denied) {
              note("无法重新绑定");
            }
          },
          1000);
    } catch (SecurityException denied) {
      note("无法重试");
    }
  }

  void check() {
    SharedPreferences p = prefs(this);
    if (!connected || !enabled(this) || !allowed(this) || !awake()) return;
    if (!p.getBoolean("armed", false) && !stoppedDuringSleep(p)) return;
    // One attempt for this standby cycle. Never replay a manual disable while awake.
    p.edit().remove("armed").commit();
    if (p.getInt("boot", -1)
        != Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, -2)) return;
    String list = services(this);
    if (contains(this, list)) {
      note("唤醒时快捷键已启用");
      handler.postDelayed(this::verifyBinding, 3500);
      return;
    }
    if (list == null
        || Settings.Secure.getInt(getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 0)
            != 1) {
      note("系统无障碍已关闭或不可用，未修改");
      return;
    }
    p.edit().remove("activePid").commit();
    String name = new ComponentName(this, Dim.class).flattenToShortString();
    try {
      if (!list.equals(services(this))) {
        note("服务列表变化，未修改");
        return;
      }
      boolean ok =
          Settings.Secure.putString(
              getContentResolver(), KEY, list.isEmpty() ? name : list + ":" + name);
      if (ok) handler.postDelayed(this::verifyBinding, 3500);
      note(ok && contains(this, services(this)) ? "已恢复快捷键设置" : "恢复失败");
    } catch (SecurityException ex) {
      note("请检查系统设置写入权限");
    }
  }

  final BroadcastReceiver screen =
      new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
          if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
            handler.removeCallbacksAndMessages(null);
            if (prefs(c).getInt("activePid", -1) != android.os.Process.myPid()) return;
            boolean armed = connected && enabled(c) && contains(c, services(c));
            prefs(c)
                .edit()
                .putBoolean("armed", armed)
                .putInt(
                    "boot",
                    Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, -1))
                .commit();
            Log.w("S55Recovery", "standby armed=" + armed);
          } else handler.postDelayed(Recovery.this::check, 1200);
        }
      };

  public void onCreate() {
    super.onCreate();
    IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
    f.addAction(Intent.ACTION_SCREEN_ON);
    registerReceiver(screen, f);
  }

  public void onListenerConnected() {
    connected = true;
    Log.w("S55Recovery", "connected");
    handler.postDelayed(this::check, 1200);
  }

  public void onListenerDisconnected() {
    connected = false;
    handler.removeCallbacksAndMessages(null);
  }

  public void onDestroy() {
    connected = false;
    handler.removeCallbacksAndMessages(null);
    unregisterReceiver(screen);
    super.onDestroy();
  }
}
