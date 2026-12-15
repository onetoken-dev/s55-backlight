package local.s55.dim;

import static android.view.KeyEvent.*;

import android.accessibilityservice.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;

public class Dim extends AccessibilityService {
  static boolean bound;
  final Handler h = new Handler(Looper.getMainLooper());
  final String key = "picture_backlight", tag = "S55Dim";
  WindowManager wm;
  LinearLayout bar;
  TextView label;
  ProgressBar progress;
  long held = -1, last;
  boolean shown;
  int captured = -1;

  public void onAccessibilityEvent(AccessibilityEvent e) {}

  public void onInterrupt() {
    reset();
  }

  public void onDestroy() {
    bound = false;
    reset();
    Recovery.prefs(this).edit().remove("activePid").remove("armed").commit();
    super.onDestroy();
  }

  public void onServiceConnected() {
    wm = getSystemService(WindowManager.class);
    bound = true;
    Recovery.remember(this);
    Log.i(tag, "ready");
  }

  void reset() {
    held = -1;
    captured = -1;
    h.removeCallbacksAndMessages(null);
    hide();
  }

  void hide() {
    if (bar != null) {
      wm.removeViewImmediate(bar);
      bar = null;
      Log.i(tag, "closed");
    }
  }

  Runnable close = this::hide;
  Runnable open =
      () -> {
        if (held >= 0) {
          shown = true;
          display();
        }
      };
  Runnable release = () -> held = -1;

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  void display() {
    if (bar == null) {
      bar = new LinearLayout(this);
      bar.setOrientation(1);
      bar.setPadding(dp(24), dp(13), dp(24), dp(13));
      GradientDrawable bg = new GradientDrawable();
      bg.setColor(0xee152030);
      bg.setCornerRadius(dp(18));
      bar.setBackground(bg);
      label = new TextView(this);
      label.setTextSize(19);
      label.setTextColor(-1);
      bar.addView(label);
      progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
      progress.setMax(100);
      progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffffcd72));
      bar.addView(progress, -1, dp(20));
      TextView hint = new TextView(this);
      hint.setText("←  −5%       →  +5%       ↑  +10%       ↓  −10%");
      hint.setTextColor(0xffc6d5e8);
      hint.setTextSize(14);
      bar.addView(hint);
      WindowManager.LayoutParams p = new WindowManager.LayoutParams(dp(420), -2, 2032, 24, -3);
      p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
      p.y = dp(44);
      wm.addView(bar, p);
    }
    int v = Settings.Global.getInt(getContentResolver(), key, 30);
    label.setText("屏幕背光     " + v + "%");
    progress.setProgress(v);
    Log.i(tag, "display " + v);
    h.removeCallbacks(close);
    h.postDelayed(close, 3000);
  }

  protected boolean onKeyEvent(KeyEvent e) {
    int c = e.getKeyCode();
    boolean down = e.getAction() == ACTION_DOWN;
    if (c == KEYCODE_HOME) {
      if (down && e.getRepeatCount() == 0) {
        held = e.getDownTime();
        shown = false;
        h.removeCallbacks(open);
        h.postDelayed(open, 550);
        h.removeCallbacks(release);
        h.postDelayed(release, 10000);
        Log.i(tag, "home down");
      } else if (!down && held >= 0) {
        h.removeCallbacks(open);
        held = -1;
        if (!shown && !e.isCanceled()) {
          hide();
          Log.i(tag, "short home " + performGlobalAction(GLOBAL_ACTION_HOME));
        }
      }
      return true;
    }
    if (!down && c == captured) {
      captured = -1;
      return true;
    }
    if (bar == null) return false;
    if (c == KEYCODE_BACK || c == KEYCODE_DPAD_CENTER || c == KEYCODE_ENTER) {
      if (down) {
        captured = c;
        hide();
      }
      return true;
    }
    if (c < 19 || c > 22) return false;
    if (down) {
      captured = c;
      if (e.getRepeatCount() > 0 && e.getEventTime() - last < 140) return true;
      last = e.getEventTime();
      int v = Settings.Global.getInt(getContentResolver(), key, 30);
      int step =
          c == KEYCODE_DPAD_UP
              ? 10
              : c == KEYCODE_DPAD_DOWN ? -10 : c == KEYCODE_DPAD_LEFT ? -5 : 5;
      int n = Math.max(5, Math.min(100, v + step));
      try {
        Settings.Global.putInt(getContentResolver(), key, n);
        display();
      } catch (SecurityException ex) {
        hide();
        Log.e(tag, "permission");
      }
    }
    return true;
  }
}
