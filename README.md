# S55 背光快捷键

在小米电视上长按主页键约 0.55 秒即可调整硬件背光。短按仍返回桌面，长按取代原有屏保快捷键。

| 亮度条显示时 | 操作 |
| --- | --- |
| ← / → | 减少 / 增加 5 个百分点 |
| ↑ / ↓ | 增加 / 减少 10 个百分点 |
| 返回或确认 | 关闭亮度条 |

背光范围为 5%–100%。长按方向键可连续调节，闲置 3 秒自动关闭。

已在 MiTV-MFTR0（HyperOS 2.0.23.0，Android 11）上测试。其他固件未必响应全局设置 `picture_backlight`。应用通过无障碍服务过滤按键，不读取窗口内容，不申请网络权限。重启后的服务恢复情况尚未验证。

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

## 许可证

[MIT](LICENSE)
