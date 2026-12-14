# Aureola

> **100% 本地离线 · 零云端 · 零账号 · 零联网权限**的智能戒指 Android 健康客户端  
> Pure Kotlin · Jetpack Compose · Material 3 Expressive · Room 24-Table Local DB

[![Android](https://img.shields.io/badge/Android-API%2026--35-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Offline](https://img.shields.io/badge/Network-0%20INTERNET%20Permission-0EA5E9)](#隐私与离线原则)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

> **免责声明 / Disclaimer**：本项目为独立个人开源项目，仅供个人学习与自用，不隶属于任何硬件厂商。应用不包含任何云端接口、埋点统计或账号体系。

---

## 为什么做这个项目

市面上的穿戴配套 App 普遍强制登录账号、数据上传云端、夹带商城与广告，且往往锁死了自动心率监测间隔。本项目从零重写了一套完全离线、轻量纯净的个人客户端：

- **真正零联网**：`AndroidManifest.xml` 中不声明 `android.permission.INTERNET`，所有健康数据只留在手机本地。
- **解锁固件原生能力**：支持 5 / 10 / 15 / 30 / 60 分钟自动心率与 HRV 监测配置、零耗电固件佩戴检测、三轴重力传感实时波形。
- **精致现代体验**：Jetpack Compose + Material 3 Expressive 动效与预见性返回、OpenGL ES 3.0 陀螺仪 3D 钛金戒指、阶梯式睡眠分期波形图、活力三环（空态竖纹 + 超标回环阴影箭头）、三款极简桌面图标一键切换。
- **数据完全归你所有**：一键导出/恢复完整 `.db` SQLite 数据库，一键导出 12 张健康数据表 UTF-8 CSV 压缩包（可直接用 Excel / Python 分析）。

---

## 核心功能一览

| 模块 | 能力 |
|---|---|
| **活力三环** | 斜 45° 饱满椭圆三环（卡路里 / 步数 / 距离）、空态纯竖纹、超 100% 叠圈投影与前进箭头、7 日迷你椭圆日历 |
| **睡眠分析** | 三层阶梯式睡眠分期波形图（支持手指拖动查看各段起止与时长）、多段归并与小睡拆分、日/周/月趋势 |
| **心率 / 血氧 / HRV** | 实时测量、自定义 5~60 分钟自动监测频率、心率区间分布、HRV 压力评估、缺失数据断点显示（不补 0） |
| **皮温 / 体重 / 运动** | 皮肤温度趋势与实测、体重 BMI 追踪、半小时步数切片汇总、7 日滚动 PAI 与 WHO 中高强度负荷 |
| **设备与 3D 交互** | OpenGL ES 3.0 3D 戒指（陀螺仪联动 + 触摸旋转）、零耗电佩戴检测、三轴传感示波器、前台保活与 15 分钟自动静默同步 |
| **个性化与数据** | 首页卡片自由拖动排序与显隐、应用内切换 3 款极简桌面图标（黑曜双环 / 钛银棱环 / 深蓝星环）、`.db` 备份恢复 + CSV 导出 |

---

## 架构设计（7 模块单向依赖）

```text
:app ──▶ :ui ──▶ :data ──▶ :ble ──▶ :protocol (纯 JVM，零 android.*)
  │        │       │
  ▼        └───▶ :domain ◀───┘      (纯 JVM，零 android.*)
:service ──────────┘
```

- **`:protocol`** — 帧协议编解码、分片重组、CRC-16/MODBUS 与数据包解析（纯 JVM 单测，行覆盖率 > 80%）
- **`:domain`** — 睡眠评分、活动汇总、HRV 统计与 PAI/WHO 运动负荷算法（纯 JVM 单测，行覆盖率 > 80%）
- **`:ble`** — 基于 Nordic Android BLE Library 的扫描、握手、串行写队列与心跳重连
- **`:data`** — Room 24 张表持久化、DataStore 偏好、日/周/月聚合与本地 `.db`/CSV 备份引擎
- **`:service`** — Android 前台保活服务与周期后台同步
- **`:ui`** — Compose + MD3E 全套页面、Vico 图表、自定义 Canvas 组件与 OpenGL ES 3.0 3D 戒指
- **`:app`** — 手写 `AppContainer` 依赖装配、SAF 文件读写、系统权限与多图标别名切换

---

## 本地构建

环境要求：JDK 17、Android SDK（`compileSdk = 35`, `minSdk = 26`, `targetSdk = 34`）。

```bash
# 运行全部 7 模块单元测试与覆盖率检查
./gradlew :protocol:test :protocol:jacocoTestCoverageVerification \
          :domain:test :domain:jacocoTestCoverageVerification \
          :ble:testDebugUnitTest :data:testDebugUnitTest \
          :service:testDebugUnitTest :ui:testDebugUnitTest

# 构建调试包
./gradlew :app:assembleDebug
```

### 正式签名包配置（可选）

在项目根目录创建 `keystore.properties`（已加入 `.gitignore`，切勿提交）：

```properties
storeFile=luckring-self-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

随后运行 `./gradlew :app:assembleRelease` 即可输出 R8 混淆压缩后的签名正式包。

---

## 隐私与离线原则

- 零 `android.permission.INTERNET` 权限，系统级阻断一切联网行为。
- 仅请求蓝牙（`BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT`）与可选前台通知权限。
- 所有健康记录仅存放于本机应用私有目录，卸载前可通过「我的 → 数据备份与导出」完整带走。

## License

源代码基于 [MIT License](LICENSE) 开源，第三方依赖授权声明见 [NOTICE](NOTICE)。
