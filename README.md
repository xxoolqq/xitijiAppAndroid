# 习题记 Android

错题录入与管理 Android 客户端（Kotlin + XML Views），由微信小程序 `xitiji` 移植而来。

## 环境

- JDK 17+
- Android SDK（compileSdk 37，minSdk 28）
- 后端服务运行在宿主机 `127.0.0.1:7088`

## 本地联调（重要）

App 内 `Api.BASE_URL` 为 `http://localhost:7088`。

Android 模拟器 / 真机里的 `localhost` 指向设备自身，不会自动指到电脑，
所以必须先把设备的 7088 端口反向映射到电脑：

```powershell
adb reverse tcp:7088 tcp:7088
```

也可以直接运行仓库内脚本：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\dev-reverse.ps1
```

> 模拟器重启、USB 重连或 adb 重启后，需要重新执行一次。
> 如果只在模拟器上调试、不想用 adb reverse，可把 `Api.BASE_URL`
> 改为 `http://10.0.2.2:7088`（模拟器访问宿主机的专用地址）。

## 构建 / 安装

```powershell
.\gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

## 常见问题

**登录页图形验证码空白 / 接口请求失败**

1. 确认宿主机后端已启动，且 `http://127.0.0.1:7088` 可访问；
2. 确认已执行 `adb reverse tcp:7088 tcp:7088`；
3. 用 `adb reverse --list` 检查映射是否存在；
4. 模拟器重启后重新执行反向映射。
