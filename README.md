<div align="center">

<img src="docs/screenshots/hero_banner.png" alt="Aureola Banner" width="100%" />

<br/>

# Aureola

**100% 本地离线 · 零云端 · 零账号的智能戒指 Android 健康客户端**

[![Release](https://img.shields.io/github/v/release/passerwow/Aureola?style=flat-square&color=5E8BFF)](https://github.com/passerwow/Aureola/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--35)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Zero Internet](https://img.shields.io/badge/Network-0%20INTERNET%20Permission-0EA5E9?style=flat-square)](#隐私与离线原则)
[![License: MIT](https://img.shields.io/badge/License-MIT-F59E0B?style=flat-square)](LICENSE)

[界面预览](#界面预览) · [对比原厂](#为什么选择-aureola) · [核心亮点](#核心亮点) · [架构设计](#架构设计) · [下载与构建](#下载与本地构建) · [隐私原则](#隐私与离线原则)

</div>

---

> **免责声明 / Disclaimer**：Aureola 为独立个人开源项目，仅供个人学习与自用，不隶属于任何硬件厂商。应用不包含任何云端接口、账号体系或统计埋点，所有健康数据严格仅保留在用户手机本地。

---

## 界面预览

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/01_home.png" alt="健康首页" width="100%" /><br/>
      <sub><b>健康首页</b><br/>活力三环 · 可拖动卡片网格</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/02_sleep.png" alt="睡眠详情" width="100%" /><br/>
      <sub><b>睡眠分析</b><br/>4 层阶梯波形（含 REM / 清醒）</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/03_vitality.png" alt="活力指标" width="100%" /><br/>
      <sub><b>活力指标</b><br/>空态竖纹 · 超标叠圈投影箭头</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/04_device.png" alt="穿戴设备" width="100%" /><br/>
      <sub><b>穿戴设备</b><br/>OpenGL 3D 陀螺仪戒指</sub>
    </td>
  </tr>
</table>

---

## 为什么选择 Aureola

| 维度 | 常见原厂闭源 App | **Aureola** |
|---|---|---|
| **联网与账号** | 强制手机号/邮箱登录，健康数据上传云端 | **零 `INTERNET` 权限**，无需账号，纯本机 Room 存储 |
| **自动监测间隔** | 往往锁定 30~60 分钟 | 解锁固件原生 **5 / 10 / 15 / 30 / 60 分钟** 自动心率与 HRV |
| **界面与广告** | 商城弹窗、VIP 会员、社区动态、表盘广告 | 纯净 **Material 3 Expressive** + 预见性返回，零广告 |
| **数据归属权** | 锁在厂商云端，难以导出原始明细 | 一键备份/恢复完整 `.db` 数据库，一键导出 **12 表 CSV 压缩包** |
| **个性化体验** | 固定样式不可定制 | 首页卡片自由拖动排序 + 应用内切换 **3 款极简桌面图标** |

---

## 核心亮点

- **活力三环与运动负荷**：饱满斜 45° 椭圆三环（卡路里 / 步数 / 距离），未运动时呈现纯垂直细竖纹，超过 100% 目标时自动叠圈并渲染环内裁切投影与前进箭头；内置 7 日滚动 PAI 与 WHO 中高强度负荷模型。
- **4 层阶梯睡眠波形**：完整解析深睡 / 浅睡 / 快速眼动（REM）/ 清醒四层结构，带竖直渐变过渡连线与手指滑动逐段查时；支持跨夜多段归并（08:30 边界 / 30 分钟间隔）与独立小睡识别。
- **全维度生理曲线**：心率、血氧、HRV 压力、皮肤温度、体重全部提供日 / 周 / 月趋势，缺失时段严格留空断点（不补 0）。
- **OpenGL ES 3.0 3D 戒指**：设备页内置实时 3D 钛金戒指，支持手机陀螺仪多角度联动与触摸自由旋转，还原内壁光电传感器细节。
- **零耗电佩戴检测 & 三轴传感**：直接解析固件原生佩戴状态，并提供三轴重力传感器实时波形示波器。
- **后台保活与静默同步**：前台常驻通知保活，断线自动指数退避重连，支持每 15 分钟静默拉取历史数据。

---

## 架构设计

严格 **7 模块单向依赖**，核心协议编解码与健康算法零 `android.*` 依赖，可在纯 JVM 下独立单测：

```text
:app ──▶ :ui ──▶ :data ──▶ :ble ──▶ :protocol (纯 JVM，零 android.*，覆盖率 > 80%)
  │        │       │
  ▼        └───▶ :domain ◀───┘      (纯 JVM，零 android.*，覆盖率 > 80%)
:service ──────────┘
```

<details>
<summary><b>展开查看 7 模块职责与技术栈清单</b></summary>

| 模块 | 职责 | 关键技术 |
|---|---|---|
| `:protocol` | 帧协议拆拼包、CRC-16/MODBUS 校验、历史/实时数据包编解码 | Pure Kotlin / JUnit4 / JaCoCo |
| `:domain` | 睡眠归并评分、活动三环、HRV 统计、PAI / WHO 运动负荷 | Pure Kotlin / `java.time` / JaCoCo |
| `:ble` | 蓝牙扫描、握手建链、串行写队列、心跳保活与断线重连 | Nordic Android BLE Library (`BSD-3`) |
| `:data` | Room 24 张本地表、DataStore 偏好、SAF `.db` 备份恢复与 CSV 导出 | Room 2.8 / DataStore / Coroutines Flow |
| `:service` | Android 前台保活服务与周期静默后台同步 | Foreground Service |
| `:ui` | Compose + MD3E 全套页面、自定义 Canvas 波形、3D 陀螺仪戒指 | Jetpack Compose / Vico 2.1 / OpenGL ES 3.0 |
| `:app` | 手写 `AppContainer` 装配、SAF 文件交互、系统权限与多图标别名 | Activity Alias / Android 12+ SplashScreen |

</details>

---

## 下载与本地构建

### 直接安装（推荐）

前往 [Releases 页面](https://github.com/passerwow/Aureola/releases/latest) 下载最新的 `Aureola-v1.0.0-release.apk` 直接安装即可（支持 Android 8.0+）。

### 从源码构建

环境要求：**JDK 17**、**Android SDK**（`compileSdk = 35`, `minSdk = 26`, `targetSdk = 34`）。

```bash
# 1. 运行全部 7 模块单元测试与覆盖率校验
./gradlew :protocol:test :protocol:jacocoTestCoverageVerification \
          :domain:test :domain:jacocoTestCoverageVerification \
          :ble:testDebugUnitTest :data:testDebugUnitTest \
          :service:testDebugUnitTest :ui:testDebugUnitTest

# 2. 构建调试包
./gradlew :app:assembleDebug
```

<details>
<summary><b>正式包签名配置（keystore.properties）</b></summary>

在项目根目录创建 `keystore.properties`（已列入 `.gitignore`，切勿提交）：

```properties
storeFile=luckring-self-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

然后运行 `./gradlew :app:assembleRelease` 即可输出经 R8 混淆与资源压缩后的签名正式包。

</details>

---

## 隐私与离线原则

- `AndroidManifest.xml` 中**不声明 `android.permission.INTERNET`**，系统级阻断任何联网行为。
- 仅请求蓝牙（`BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT`）及可选前台通知权限。
- 换机或重装前，可在「我的 → 数据备份与导出」中一键导出完整 `.db` 数据库，随时原样恢复。

---

## 开源协议与致谢

- 本项目源代码基于 [MIT License](LICENSE) 开源。
- 第三方开源库授权声明见 [NOTICE](NOTICE)（感谢 Nordic Semiconductor、Vico、Jetpack Compose / Room / DataStore 等开源社区）。
