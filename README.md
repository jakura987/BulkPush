# BulkPush

Android 单模块工程。首页支持设置自动连接前缀（默认小写 `cc`）、蓝牙搜索和全部断开。搜索页按地址区分同名子机，逐台建立连接并保留已有连接。关键词只过滤显示结果。可取消、重连或单独断开。批量推送入口尚未接入任务调度。

## 源码来源

- 一代项目 `c_hospital`，分支 `release/1.0.6.10`，提交 `af3c9017`。
- `transport/` 来自 `com.intellizon:lib_bluetooth:1.0.4.15` 源码包。改用项目内包名，移除了类图注解和生成文件，调整了串行队列的取消处理。底层继续使用 `com.uber.rxcentralble:rx-central-ble:1.2.2`。
- `bt/ServiceInfo.kt` 包含服务和特征 UUID。`di/AppBTModule.kt` 配置 MTU、扫描周期和一代无响应写入方式。
- `communication/` 保留一代编码、部位索引和方案下发。使用新版固件的部位索引格式，不查询版本与电量。

## 使用入口

通过 Hilt 注入 `bluetooth/BluetoothManager`。上层负责运行时权限和蓝牙开关。Android 12 及以上需要附近设备扫描和连接权限，较早版本申请精确位置权限。

1. 订阅 `scan(namePrefix)` 获取扫描结果。取消订阅结束扫描。
2. 用 `deviceFor(scan)` 获取按 MAC 复用的子机，再调用 `connect()`。完成 MTU 协商、通知订阅后即视为通信就绪。
3. 用 `connectedDevices()` 获取全部就绪子机，不按电量筛选。用 `saveTherapy(device, dto)` 指定目标子机，使用保存命令 `0x22`。每台设备独立创建 DTO。普通推送 `0x20` 仅在协议层保留。
4. 使用完毕时调用 `release(address)` 断开并释放该地址的连接组件。

单方案总超时 10 秒。名称、基础参数、通道及部位描述逐包写入并等待协议应答，各使用 200 ms 超时参数。超时后子机可能已保存，重试前需确认状态。

## 验证

在项目根目录运行 `gradlew.bat :app:assembleDebug :app:testDebugUnitTest`。
`ProtocolTest` 使用模拟通信验证应用层发包与回包，不覆盖真实 GATT、固件时序或存储结果。真机联调时需重点核对新版固件的描述应答及索引 37、38。
