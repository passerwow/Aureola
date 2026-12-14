# LuckRing 自用版架构与协议裁定文档

> 本文件为项目活文档，记录当前 7 模块离线架构、协议规范要点与关键工程裁定。

---

## 一、阶段 0 技术选型结论

| 方向 | 选型 / 坐标 | License | 决策 | 说明 |
|---|---|---|---|---|
| BLE 连接层 | `no.nordicsemi.android:ble-ktx:2.11.0` | BSD-3-Clause | 采用 | 稳定版，内建串行队列、重连、配对；在 `:ble` 模块内封装，不向 `:data`/`:ui` 泄漏库类型 |
| 图表 | `com.patrykandpatrick.vico:compose-m3:3.4.0` | Apache-2.0 | 采用 | Compose 原生；缺失数据按连续段拆分多个 `series` 显示断点，不补 0 |
| 本地数据库 | `androidx.room:room-runtime/ktx/compiler:2.8.5` | Apache-2.0 | 采用 | 24 张表按 05 章全部建表，MVP 写入核心 6 张，禁止破坏性迁移，手写 `Migration` |
| 本地配置 | `androidx.datastore:datastore-preferences:1.3.0` | Apache-2.0 | 采用 | 缓存已绑定 MAC、`DEVINFO`、目标与开关 |
| UI & 导航 | `androidx.compose:compose-bom:2025.05.00`、`navigation-compose:2.9.0`、`activity-compose:1.10.1` | Apache-2.0 | 采用 | 纯 Compose + M3，单 Activity，无 XML 布局，适配 `compileSdk 35` + AGP 8.13.2 |
| 依赖注入 | 手写 `AppContainer`（ServiceLocator） | — | 自研 | 轻量无注解生成开销，选定后不中途更换 |
| 日期时间 | `java.time.Instant` / `Duration` / `ZoneId` | JDK 标准库 | 采用 | `minSdk 26` 原生支持，纯 JVM 可测，零三方依赖 |
| 日志 | `com.jakewharton.timber:timber:5.0.1` | Apache-2.0 | 采用 | 便于后续按需扩展日志导出 |
| 测试与覆盖率 | `junit:junit:4.13.2`、`kotlinx-coroutines-test:1.11.0`、JaCoCo `0.8.13` | EPL-1.0 / Apache-2.0 | 采用 | 纯 JVM 覆盖 `:protocol` 与 `:domain` > 80% |
| 协议编解码 / 算法 | `:protocol` / `:domain` 自研 | — | 自研 | 私有协议与评分公式，严禁引入 `android.*` |

参考借鉴项目（遵循各自 License）：
- `RWFitSDK/RW_Android_SDK`（MIT）：SDK 分层与权限声明思路
- `zazaulola/ringlink`（MIT）：纯离线、零 `INTERNET` 权限、缺失时段不补 0 思路
- `android/nowinandroid`（Apache-2.0）：版本目录与 `StateFlow` `UiState` 模式
- `Freeyourgadget/Gadgetbridge`（AGPL-3.0）：仅借鉴统一设备适配器抽象思路，严禁复制代码

---

## 二、模块划分与单向依赖

```text
app (组合根 AppContainer + MainActivity)
 ├── ui ──▶ data ──▶ ble ──▶ protocol (纯 JVM，禁止 android.*)
 │    └───▶ domain (纯 JVM，禁止 android.*)
 │          ▲
 │     data ┘
 └── service ──▶ data, ble, protocol
```

---

## 三、已裁定的核心协议规则（仅实现 `CEProtocolB`，不碰旧协议 `a.java`）

1. **单包大小与多段拆包（Q1）**
   - 固定每包 20 字节。
   - 头包（`b[0] == 0`）：10 字节帧头 + 最多 10 字节正文（`b[10..19]`）。
   - 续包（`i >= 1`）：**无 10 字节帧头**，`b[0] = i`（或大包 `dataType = 131` 超过 255 段时 `0xFE` / `0xFF`），`b[1..19]` 为最多 19 字节正文，对应正文偏移 `10 + (i - 1) * 19`。
   - 总续包数 `pageCount(len, dataType)`：`len <= 10` 为 `0`；否则 `ceil((len - 10) / 19)`，非 `131` 类型上限 `255`。

2. **帧头字段与字节序修正（E1、E2、E3）**
   - `[0]`：`0`（恒 0，头包标记）
   - `[1]`：`devType`（设备类型）
   - `[2]`：`totalPage`（总续包数；超过 255 时写 `0xFF`）
   - `[3]`：`n`（透传占位）
   - `[4]`：`cmd`
   - `[5]`：`dataType`
   - `[6..7]`：CRC-16/MODBUS（小端，默认关闭开关 `ProtocolConfig.checkCrc = false`，发送写 `0`、接收不校验，与原厂一致）
   - `[8..9]`：`dataLen`（**小端**，原文档写大端为错）
   - `[10..19]`：前 10 字节正文

3. **确认回执与免回执（E4）**
   - App→设备 ACK：20 字节，`[0]=0, [1]=devType, [2]=0, [3]=n, [4]=4 (REQUEST), [5]=dataType, [6..7]=0, [8]=1, [9]=0, [10]=1(成功)或3(校验错)`。
   - 设备→App ACK：头包 `(b[4] & 0x0F) == 4` 时解码为内部 `cmd = -99`，1 字节载荷映射为 `1→-101(成功)`、`2→-102(失败)`、`3→-103(校验错)`、`4→-104(完成)`、其它 `→-100(未知)`。
   - 完整业务包解码后，普通包标记 `cmd = -10001 (APP_ACK)`，`dataType == 144 (MOTION_DATA)` 标记 `cmd = -10002 (APP_NO_ACK)`。

4. **通道发现、心跳与设备信息（Q2、Q3、Q4）**
   - 服务 UUID：`0000f618-0000-1000-8000-00805f9b34fb`，不硬编码读写特征 UUID，按 `PROPERTY_NOTIFY (0x10)` 动态区分收发通道，CCCD `00002902-0000-1000-8000-00805f9b34fb`。
   - 心跳：`cmd = 3 (SEND_NO_ACK)` + `dataType = 6 (SLEEP)` + 空载荷；仅前台每 3s 检查，5s 内收包跳过，10s 超时，连续 3 次触发重连；任意 `dataType != 6` 收包均刷新存活时间。
   - `DEVINFO (2)`：App 发 `cmd = 3, dataType = 2` 空载荷请求；响应为 6 字节或 7 字节（`items == 12` 时多 `[6]` 作 `customerIdHigh`）纯无符号字节；`softwareVersion = "$customerId.$hardwareId.$codeId.$pictureId.$fontId"`。

5. **数据库与睡眠分级（Q5、Q6）**
   - Room 24 张表一次全建，MVP 写入核心 6 张；手写 `Migration`。
   - 睡眠三档：`< 60 min` 丢弃；`>= 180 min` 或 `deep + light >= 120 min` 有效并算分；中间档写记录但 `sleepScore = null`，不计入周/月平均分。

6. **本机构建环境与发版规范（Q7）**
   - `JAVA_HOME = D:\dev\jdk\jdk-21.0.13.1+2`
   - `ANDROID_SDK = D:\dev\android-sdk`
   - `GRADLE_USER_HOME = D:\dev\cache\gradle`（已缓存 Gradle 8.14）
   - 每次打包测试必须递增 `versionCode` 与 `versionName`，安装包文件名固定带版本号（`LuckRingSelf-v<versionName>-debug.apk`）。
