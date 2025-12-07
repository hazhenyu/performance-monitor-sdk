# 性能监控SDK

## 一、项目说明

这是一个Android性能监控SDK，实现了**流畅性监控**和**ANR监控**两个核心功能。

SDK作为独立模块存在，不耦合主APP，可以方便地集成到其他项目中使用。

## 二、功能实现

### 1. 流畅性监控

采用 **Choreographer** 方案监控FPS。

Choreographer是Android系统协调动画和绘制的类，每次VSYNC信号来时会回调。通过注册FrameCallback统计回调次数，就能算出帧率。两帧间隔超过16.67ms就算丢帧。

这个方案比传统的Handler消息循环方案更准确，因为直接挂在渲染流程上。

### 2. ANR监控

使用 **SIGQUIT信号捕获** 方案（Native层实现）。

系统检测到ANR时会发送SIGQUIT信号，我们在Native层注册信号处理器来捕获。同时配合Watchdog方案作为备用，确保检测可靠。

## 三、项目结构

```
MyDemo/
├── app/                                # Demo应用
│   └── AppMainActivity.java            # 功能演示界面
│
├── performance-monitor-sdk/            # SDK模块（独立）
│   ├── PerformanceMonitor.java         # SDK入口
│   ├── fps/FPSMonitor.java             # FPS监控
│   ├── anr/ANRMonitor.java             # ANR监控
│   ├── anr/ANRWatchdog.java            # Watchdog
│   └── cpp/anr_monitor.cpp             # Native信号捕获
```

## 四、使用方法

```java
// 1. 初始化
PerformanceMonitor.init(getApplication())
    .setFPSCallback(fpsInfo -> {
        // FPS回调
    })
    .setANRCallback(anrInfo -> {
        // ANR回调
    });

// 2. 启动监控
PerformanceMonitor.get().start();

// 3. 停止监控
PerformanceMonitor.get().stop();
```

## 五、运行环境

- Android Studio
- minSdk 24
- NDK
