# S55 背光快捷键

在小米电视上长按主页键约 0.55 秒即可调整硬件背光。短按仍返回桌面，长按取代原有屏保快捷键。

| 亮度条显示时 | 操作 |
| --- | --- |
| ← / → | 减少 / 增加 5 个百分点 |
| ↑ / ↓ | 增加 / 减少 10 个百分点 |
| 返回或确认 | 关闭亮度条 |

背光范围为 5%–100%。长按方向键可连续调节，闲置 3 秒自动关闭。

已在 MiTV-MFTR0（HyperOS 2.0.23.0，Android 11）上测试。其他固件未必响应全局设置 `picture_backlight`。应用通过无障碍服务过滤按键，不读取窗口内容，不申请网络权限。重启后的服务恢复情况尚未验证。

## 遥控器实测

测试设备为小米电视 S55（MiTV-MFTR0，HyperOS 2.0.23.0.RFTMATV，Android 11），搭配小米蓝牙语音遥控器（2717:32B8）。下面记录的是同一次测试中按顺序执行的五组操作。每一行的起始界面都取决于上一行的结果。

### 启用服务前

| 顺序 | 实体操作 | 起始界面 | 观察到的结果 |
| --- | --- | --- | --- |
| 1 | 长按菜单 2.75 秒 | BT 0.9.45 播放页 | 按下约 400 毫秒后，小米快捷面板 SmartPanel 弹出 |
| 2 | 双击菜单 | SmartPanel | 收到两组按下和松开事件，焦点仍在面板。未单独验证播放页双击 |
| 3 | 长按返回 3.55 秒 | SmartPanel | 面板关闭，焦点短暂回到播放页，随后退到 BT 首页 |
| 4 | 双击主页 | BT 首页 | 回到小米桌面，未观察到单独的双击功能 |
| 5 | 长按主页 2.25 秒 | 小米桌面 | 打开小米屏保 |

表中时长是当次实际按住的时间。两次双击中，第一次松开到第二次按下均间隔约 45 毫秒。应用判断长按主页只需约 550 毫秒。

**为什么选长按主页？** 菜单键已有快捷面板，返回键可能退出播放，双击主页也会离开播放器。选用长按主页可以单手操作，同时保留音量键和短按回桌面。代价是服务启用期间无法用这个手势打开屏保。需要原快捷键时，停用本服务即可。

### 启用服务后

在 BT 播放页长按主页，亮度条出现，播放器保持前台。按右键后背光从 30% 升至 35%，再按左键回到 30%。短按主页成功回到小米桌面。另一次独立测试中，写入背光值 30 → 50 → 30 时，现场观察到屏幕先变亮再变暗。

上下键后来改为每次增减 10 个百分点。该版本已编译、安装并确认服务启动，尚未记录上下键的实体按键复测。其他应用、HDMI 输入及重启后的表现也有待验证。

## 构建

使用 JDK 17、Android SDK Platform 30、Build Tools 34.0.0 和 zip。设置 `ANDROID_HOME` 指向 SDK，或分别指定 `ANDROID_JAR` 和 `BUILD_TOOLS`。

覆盖安装必须使用与电视现有版本相同的密钥。请保管好密钥及密码。构建脚本默认读取本地的 `.signing/local.jks`，也可以通过 `S55_KEYSTORE` 指定路径。

仅在首次独立部署且没有旧密钥时，生成自己的签名密钥。

```sh
mkdir -p .signing
keytool -genkeypair -keystore .signing/local.jks -alias s55 -keyalg RSA -validity 10000 -dname CN=S55
```

运行 `./build.sh`，按提示输入签名密码，生成 `build/S55.apk`。

## 安装与停用

确认 adb 只连接目标电视后执行以下命令。`WRITE_SECURE_SETTINGS` 是高权限授权，仅用于写入背光设置。

```sh
adb install -r build/S55.apk
adb shell pm grant local.s55.dim android.permission.WRITE_SECURE_SETTINGS
```

在电视无障碍设置中启用「S55 背光快捷键」。应用没有桌面图标。若系统隐藏该入口，可用以下命令保留已有服务并追加本服务。

```sh
adb shell 'v=$(settings get secure enabled_accessibility_services)
[ "$v" = null ] && v=""
case "$v" in
  *local.s55.dim/*) ;;
  *) settings put secure enabled_accessibility_services "${v:+$v:}local.s55.dim/.Dim" ;;
esac
settings put secure accessibility_enabled 1'
```

停用该服务即可恢复原按键行为。卸载可执行 `adb uninstall local.s55.dim`。

## 给开发者和 Agent

先阅读[遥控器实测](#遥控器实测)，区分实测结果和下列预期行为。仓库入口见 [AGENTS.md](AGENTS.md)。

| 任务 | 入口与约束 |
| --- | --- |
| 修改按键 | [Dim.java](Dim.java) 的 `onKeyEvent` 处理主页按下和松开。短按调用 `GLOBAL_ACTION_HOME`，长按显示悬浮条。条未显示时应把方向键留给前台应用 |
| 修改步长或提示 | 同步更新 `onKeyEvent`、`display()` 和本文顶部操作表。范围 5–100，连续按键间隔至少 140 毫秒，闲置 3 秒关闭 |
| 核对系统接口 | 包名 `local.s55.dim`，服务 `local.s55.dim/.Dim`。通过 `Settings.Global` 读写 `picture_backlight`。权限与按键过滤见 [清单](AndroidManifest.xml) 和 [无障碍配置](res/xml/keys.xml) |
| 构建与部署 | [build.sh](build.sh) 负责构建、签名和校验，输出 `build/S55.apk`。按[构建](#构建)和[安装与停用](#安装与停用)操作，签名不匹配时保留原安装，不自动卸载 |

### 复测流程

1. 先确认目标设备。只做文档更新时无需连接电视。涉及实机测试时，先记录当前背光、服务启用状态和前台应用。
2. 按下表用实体遥控器复测。先确认亮度条已经出现再按方向键，避免误操作播放器。每次调节后读取背光值，并观察实际亮度变化。
3. 将测试改变的背光恢复为原值，核对原有无障碍服务仍在运行。记录机型、固件、起始界面、预期与实测差异。不要上传完整设备日志。

| 条件 | 预期结果 |
| --- | --- |
| 播放页短按主页 | 返回桌面，不出现亮度条 |
| 播放页长按主页约 1 秒，松开 | 出现亮度条，保持播放页，不进入屏保 |
| 从 40% 依次按 ↑ ↓ → ← | 50% → 40% → 45% → 40% |
| 亮度条显示时，分别测试返回、确认、闲置 3 秒 | 每种方式都应关闭亮度条，前台应用不退出 |
| 亮度条关闭后按方向键或音量键 | 原应用或系统正常响应，背光不变 |
| 在 5% 按 ↓，在 100% 按 ↑ | 分别保持 5% 和 100% |

以下命令只读取状态。多台设备同时连接时，在每条 `adb` 命令后加 `-s 设备序列号` 指定目标。

```sh
adb devices -l
adb shell settings get global picture_backlight
adb shell settings get secure enabled_accessibility_services
adb shell 'dumpsys window | grep mCurrentFocus'
adb shell 'dumpsys accessibility | grep S55'
adb shell logcat -d -s S55Dim
```

排查按键映射时，可在获准测试期间运行 `adb shell getevent -lt`，结束后按 Ctrl+C。该遥控器的原始事件为 `KEY_COMPOSE`、`KEY_BACK`、`KEY_HOME`，分别对应 Android 的菜单（82）、返回（4）、主页（3）。原始事件只能证明按键已上报，还需对照前台窗口和实际屏幕。模拟按键无法完整验证蓝牙遥控器的长按和双击时序。

## 许可证

[MIT](LICENSE)
