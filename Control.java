package local.s55.dim;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

public class Control extends Activity {
  TextView summary;
  Button toggle;

  protected void onCreate(Bundle b) {
    super.onCreate(b);
    LinearLayout root = new LinearLayout(this);
    root.setGravity(Gravity.CENTER);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(0xff101a29);
    summary = new TextView(this);
    summary.setTextSize(19);
    summary.setTextColor(0xfff0f5ff);
    summary.setLineSpacing(4, 1.3f);
    root.addView(summary);
    toggle = new Button(this);
    root.addView(toggle);
    toggle.setOnClickListener(
        v -> {
          Recovery.prefs(this)
              .edit()
              .putBoolean("enabled", !Recovery.enabled(this))
              .remove("armed")
              .commit();
          refresh();
        });
    setContentView(root);
    toggle.requestFocus();
  }

  protected void onResume() {
    super.onResume();
    refresh();
  }

  void refresh() {
    SharedPreferences p = Recovery.prefs(this);
    long when = p.getLong("when", 0);
    String last =
        when == 0
            ? "暂无唤醒记录"
            : android.text.format.DateFormat.format("MM-dd HH:mm", when)
                + "  "
                + p.getString("last", "");
    summary.setText(
        "S55 背光快捷键  ·  1.3\n\n长按主页调节背光，短按返回桌面\n快捷键设置  "
            + (Recovery.contains(this, Recovery.services(this)) ? "已启用" : "未启用")
            + "     通知访问  "
            + (Recovery.allowed(this) ? "已授权" : "未授权")
            + "\n待机恢复  "
            + (Recovery.enabled(this) ? "开" : "关")
            + "     "
            + last
            + "\n\n仅在待机前已启用时尝试恢复，需要通知访问权限。\n关闭开关会停止自动恢复，保留现有系统授权。\n");
    toggle.setText(Recovery.enabled(this) ? "关闭待机恢复" : "开启待机恢复");
  }
}
