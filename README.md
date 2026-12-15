<div align="center">

<img src="docs/screenshots/hero_banner.png" alt="Aureola 预览横幅" width="100%" />

<br/>

# Aureola

**不联网、不注册、没广告的自用智能指环安卓客户端**

[![最新版本](https://img.shields.io/github/v/release/passerwow/Aureola?label=版本&style=flat-square&color=5E8BFF)](https://github.com/passerwow/Aureola/releases/latest)
[![系统要求](https://img.shields.io/badge/安卓-8.0%20及以上-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/)
[![完全离线](https://img.shields.io/badge/网络权限-完全不联网-0EA5E9?style=flat-square)](#隐私和离线说明)
[![开源协议](https://img.shields.io/badge/协议-MIT-F59E0B?style=flat-square)](LICENSE)

[界面长啥样](#界面长啥样) · [先说适配范围](#先说清楚适配范围) · [为什么自己写一个](#为什么自己写一个) · [都有什么功能](#都有什么功能) · [下载怎么用](#下载怎么用)

</div>

---

## 先说清楚适配范围

> **重要提醒**：这个软件是我**专门针对自己手上这款智能指环**（原厂配套用 LuckRing 的那批，实测固件 `739.1.2.2.0`）从零写来自用的，**没法打包票能兼容其他品牌、或者不同蓝牙协议的智能戒指和手环**。  
> 如果你手里刚好是同款或同协议的戒指，欢迎直接拿去用；项目纯属个人自用开源，和任何硬件厂商都没有关系。

---

## 界面长啥样

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/01_home.png" alt="健康首页" width="100%" /><br/>
      <sub><b>健康首页</b><br/>三环进度 · 卡片可自由拖动</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/02_sleep.png" alt="睡眠详情" width="100%" /><br/>
      <sub><b>睡眠分析</b><br/>4 层阶梯波形（含快速眼动）</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/03_vitality.png" alt="活力指标" width="100%" /><br/>
      <sub><b>活力指标</b><br/>空态竖纹 · 超标叠圈投影箭头</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/04_device.png" alt="穿戴设备" width="100%" /><br/>
      <sub><b>穿戴设备</b><br/>3D 陀螺仪戒指 · 5 分钟心率</sub>
    </td>
  </tr>
</table>

---

## 为什么自己写一个

原厂软件用着实在难受：一打开就要手机号注册登录、数据全往云上传、首页塞满商城和会员广告，而且把自动测心率的间隔锁死在 30~60 分钟。干脆自己重写一个干净的：

| 对比项 | 原厂软件常见槽点 | **Aureola** |
|---|---|---|
| **登录和联网** | 强制注册账号，数据传云端 | **完全没有联网权限**，装完直接连蓝牙，数据只存你手机里 |
| **自动监测频率** | 锁死 30~60 分钟不能改短 | 快捷选 5/10/15/30/60 分钟，也支持**自定义 5~240 分钟**（固件最低 5 分钟） |
| **广告和杂项** | 商城、会员、社区、表盘广告一大堆 | 干干净净只有「健康 / 设备 / 我的」三栏，零广告 |
| **数据归谁** | 锁在厂商服务器，换软件就全没了 | 一键导出/恢复本地数据库，也能一键打包导出 Excel 表格 |
| **个性化** | 固定版面不能改 | 首页卡片随便拖动排序隐藏，内置 **3 款极简桌面图标**随时换 |

---

## 都有什么功能

- **活力三环**：卡路里、步数、距离三个斜椭圆环。没运动的时候显示细竖纹，超过每日目标会自动叠出第二圈，带阴影和前进小箭头；上面还有最近 7 天的迷你小环日历。
- **睡眠 4 层阶梯波形**：把深睡、浅睡、快速眼动（REM）、清醒分成四层画出来，手指在图上左右滑就能看每一段具体的起止时间和分钟数；半夜起夜再睡会自动拼成同一觉，白天小睡单独算。
- **心率 / 血氧 / HRV 压力 / 皮温 / 体重**：支持手动实时测量和定时自动采样，自动心率和 HRV 可以自己填任意分钟数（5~240 分钟，写入后自动回读确认）；所有曲线在没戴戒指的时段直接留空断点，不会瞎补 0。
- **3D 戒指与传感器**：设备页能看立体的 3D 戒指，晃动手机或用手指划都能转角度；内置固件零耗电佩戴检测（摘下还是戴着一目了然），还能看三轴重力传感实时波形。
- **后台保活与自动同步**：开着常驻通知可以后台稳稳连着戒指，断线自动重连，每 15 分钟悄悄同步一次数据。
- **本地备份与导出**：支持按时间范围（全部 / 近 7 天 / 近 30 天 / 自定义起止日期）备份 `.db` 或导出 CSV 表格，也支持**按时间合并导入**，只补回指定日期而不覆盖本机新数据。
- **3 款极简桌面图标**：在「我的 → App 设置」里可以直接在「黑曜双环 / 钛银棱环 / 深蓝星环」之间切换，不用装第三方图标包。

---

## 下载怎么用

1. 点这里去 [Releases 发布页](https://github.com/passerwow/Aureola/releases/latest) 下载最新的 `Aureola-v1.0.0-release.apk`，装到手机上（安卓 8.0 及以上都能用）。
2. 打开软件后，点「设备」页右上角的 `+` 号扫描并连接你的戒指，授予蓝牙权限就能开始用了。
3. 以后想换手机或者卸载重装前，记得先在「我的 → 数据备份与导出」里备一份数据。

---

## 隐私和离线说明

- 安装包里**压根没写联网权限**，手机系统层面就把它断网了，不可能偷跑流量或上传任何健康隐私。
- 只会用到蓝牙权限（连戒指）和可选的通知权限（后台保活通知）。
- 全部数据都存在你本机，你随时可以备份、导出或清空。

---

<details>
<summary><b>开发者看这里：项目模块结构与本地编译方法（点击展开）</b></summary>

### 7 模块单向依赖结构

```text
:app ──▶ :ui ──▶ :data ──▶ :ble ──▶ :protocol (纯 JVM，零 android.* 依赖)
  │        │       │
  ▼        └───▶ :domain ◀───┘      (纯 JVM，零 android.* 依赖)
:service ──────────┘
```

- `:protocol`：蓝牙数据包拆拼、校验与编解码（纯 JVM 单测）
- `:domain`：睡眠归并评分、活力三环、HRV 与运动负荷计算（纯 JVM 单测）
- `:ble`：基于 Nordic Android BLE Library 的扫描、连接、串行队列与心跳重连
- `:data`：Room 24 张本地表、偏好存储、本地 `.db` 备份恢复与 CSV 导出
- `:service`：前台常驻保活与定时后台同步服务
- `:ui`：Jetpack Compose 界面、自定义图表与 OpenGL ES 3.0 3D 戒指
- `:app`：应用入口、系统文件读写、权限检查与多桌面图标别名

### 本地编译（需要 JDK 17 + Android SDK）

```bash
# 跑一遍全部单元测试
./gradlew :protocol:test :domain:test :ble:testDebugUnitTest :data:testDebugUnitTest :service:testDebugUnitTest :ui:testDebugUnitTest

# 打调试包
./gradlew :app:assembleDebug
```

如果要打自己的正式签名包，在根目录建一个 `keystore.properties`（已被 `.gitignore` 忽略，不会误提交）：

```properties
storeFile=你的密钥文件名.jks
storePassword=密钥库密码
keyAlias=别名
keyPassword=别名密码
```

再执行 `./gradlew :app:assembleRelease` 即可。

</details>

---

## 开源协议

本项目代码采用 [MIT License](LICENSE)，用到的开源组件声明见 [NOTICE](NOTICE)。
