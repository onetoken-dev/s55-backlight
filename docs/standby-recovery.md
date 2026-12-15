# 小米 S55 待机后长按主页失效，如何排查和恢复

**先看服务是否真正连上。** 在这台 S55 上，待机时小米电源管理会强制停止应用。唤醒后，即使系统设置里重新出现了快捷键，Android 仍可能没有把遥控器事件交给它。v1.3 会检查实际连接，必要时重新绑定一次。

## 电视用户先试这三步

1. 按 [README 的待机恢复说明](../README.md#待机恢复13可选)授权通知访问，在「S55 背光快捷键」中确认待机恢复已开启。只用手动调光可以不授予通知访问。
2. 用遥控器待机约 15 秒，开机后等 12 秒，长按主页约 1 秒。出现亮度条后不操作，约 3 秒自动关闭。测试无需调整背光。
3. 如果仍然出现屏保，打开应用查看最近一次恢复结果。在无障碍设置中单独关闭再开启「S55 背光快捷键」，保留小爱同学等其他服务。若电视隐藏了入口，参照 [安装与停用](../README.md#安装与停用) 和下方诊断表。

要停用自动恢复，先关闭应用内的开关。撤销通知访问是单独的操作。通知访问允许系统把通知交给应用，当前版本只利用服务连接回调，不读取或保存通知内容，也不申请联网权限。

## 怎么定位到待机强停

测试环境为小米电视 S55（MiTV-MFTR0），HyperOS 2.0.23.0.RFTMATV，Android 11。初次故障时，应用仍在，写入系统设置的权限也在，包状态却是 `stopped=true`，无障碍列表中只剩小爱同学。电视当时已连续运行多天。

最初只看到多个进程同时退出，无法单凭时间认定是定时清理。随后用实体电源键复现，息屏与进程退出发生在同一秒，系统日志明确记录了 `MitvActivityManagerService` 由电源管理触发 `killAllThirdApp`，目标包括本应用。这个证据解释了复现时的故障。早先那次退出没有完整的触发日志。

| 版本 | 实测现象 | 后续改动 |
| --- | --- | --- |
| 1.1 | 唤醒后通知监听服务重新运行，快捷键仍未启用。推测息屏时来不及记录状态 | 提前在快捷键服务连接时保存状态，增加退出记录核对 |
| 1.2 | 设置里已有本服务，但它出现在 `Crashed services`，没有出现在 `Bound services`。只移除再补回本组件后，按键恢复 | 在写回后检查连接，未连接时有限重试 |
| 1.3 | 原进程被强停，新进程自动重新绑定。长按主页成功唤出亮度条 | 保留手动开关和最近一次恢复结果，方便复测 |

## v1.3 的恢复流程

- **提前记录。** [Dim.java](../Dim.java) 的 `onServiceConnected()` 设置进程内的 `bound` 标记，并调用 [Recovery.remember()](../Recovery.java) 保存进程号、启动计数、连接时间和累计深度休眠时间。正常销毁时清除标记。
- **识别待机。** 系统重连通知监听服务或发出亮屏广播后，延迟 1.2 秒检查。优先使用息屏时保存的启用状态。若缺失，Android 11 上用旧进程退出记录和至少 1 秒的新增深度休眠作为辅助判断。仅凭退出原因无法排除人为强停，厂商描述格式变化也可能使判断失效。
- **补回本组件。** 恢复开关、通知授权、交互状态和启动计数都要通过检查。若本组件缺失，系统无障碍总开关必须仍然开启。写入前重新核对列表，保留已有服务。恢复过程不改变背光，不开启 ADB。
- **确认服务连接。** [Recovery.verifyBinding()](../Recovery.java) 在 3.5 秒后检查同进程的 `Dim.bound`。若本组件仍在列表中却未连接，且列表中还有其他服务，只移除本组件。1 秒后确认列表未被其他操作修改，再补回，2.5 秒后记录结果。若只剩本服务，跳过重试，避免关闭系统无障碍。开关和状态页见 [Control.java](../Control.java)。

## 给维护者的诊断步骤

在已授权且只连接目标电视的环境执行。ADB 仅用于观察。部分固件会在待机后关闭 ADB，先用实体遥控器测试，再重新开启调试取证。

```sh
adb shell settings get secure enabled_accessibility_services
adb shell dumpsys accessibility
adb shell dumpsys activity exit-info local.s55.dim
adb shell dumpsys activity services local.s55.dim
adb shell logcat -d -s S55Recovery S55Dim
adb shell settings get global picture_backlight
```

| 观察结果 | 下一步 |
| --- | --- |
| 只有小爱同学，或缺少 `local.s55.dim/.Dim` | 检查应用开关、通知访问、设置写入授权及退出记录 |
| 只有「已恢复快捷键设置」 | 等待绑定检查，查看 `Bound services` 和 `Crashed services`，暂时不能判定成功 |
| 「未重试，避免关闭系统无障碍」 | 当前没有其他服务可保留，需手动检查本服务 |
| 出现「重新绑定成功」或「快捷键已连接」 | 用实体遥控器验证 `home down`、`display`、`closed`，核对显示值与背光值 |
| 亮度条出现但画面不变 | 分开检查设置写入权限和厂商背光接口，不要反复重绑按键服务 |

### 2026-12-15 实测时间线（北京时间）

| 时间 | 证据 |
| --- | --- |
| 22:14:26 | 进入待机，原应用进程被强停 |
| 22:14:40 | 电视亮屏 |
| 22:14:48 | 新进程输出 `S55Dim: ready` |
| 22:14:50 | 恢复服务记录「重新绑定成功」 |
| 22:15:29–33 | 实体主页键触发亮度条，显示 40%，随后自动关闭 |

本轮没有通过 ADB 修复服务。小爱同学仍启用，背光保持 40%。测试覆盖了一次约 14 秒的待机，尚未覆盖隔夜待机、多次循环和整机断电重启。启动计数改变后，旧的待机记录不会用于恢复。

## 参考资料与适用范围

- [Aerial TV 的 MiTV-MFTR0 适配记录](https://github.com/pengchujin/aerial-tv/blob/main/docs/devices/xiaomi-mitv-mftr0.md) 提供了待机强停和通知监听重连的排查思路。本文的版本演进、重试时序和实测结果来自本项目。
- [Aerial TV 的 MiTV-MFTP0 适配记录](https://github.com/pengchujin/aerial-tv/blob/main/docs/devices/xiaomi-mitv-mftp0.md) 用作不同固件恢复行为的对照。该机型的恢复耗时不能直接套用到 S55。
- Android 官方的 [NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService) 和 [AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService) 说明两类服务的连接回调。具体固件是否会在强停后重新绑定，需要实测。
- Android 官方的 [ApplicationExitInfo](https://developer.android.com/reference/android/app/ApplicationExitInfo) 和 [SystemClock](https://developer.android.com/reference/android/os/SystemClock) 说明退出记录、时间戳和两种系统时钟。两个时钟的差值可估算累计深度休眠时间，单独使用不能确定某次退出原因。
