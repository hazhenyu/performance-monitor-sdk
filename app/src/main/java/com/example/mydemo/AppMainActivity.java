package com.example.mydemo;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.perfmonitor.PerformanceMonitor;
import com.example.perfmonitor.anr.ANRMonitor;
import com.example.perfmonitor.fps.FPSMonitor;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * SDK功能演示页面
 * 可以测试FPS监控和ANR监控
 */
public class AppMainActivity extends AppCompatActivity {
    
    private static final String TAG = "PerformanceDemo";
    
    // UI组件
    private TextView tvFpsValue;
    private TextView tvFpsStatus;
    private TextView tvDroppedFrames;
    private TextView tvMonitorStatus;
    private TextView tvLogOutput;
    private ScrollView scrollLog;
    
    private Button btnStartMonitor;
    private Button btnStopMonitor;
    private Button btnSimulateJank;
    private Button btnSimulateANR;
    private Button btnClearLog;
    
    // Handler
    private Handler mainHandler = new Handler(Looper.getMainLooper());
    
    // 日志StringBuilder
    private StringBuilder logBuilder = new StringBuilder();
    
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_performance_demo);
        
        initViews();
        initSDK();
        setupListeners();
    }
    
    private void initViews() {
        tvFpsValue = findViewById(R.id.tv_fps_value);
        tvFpsStatus = findViewById(R.id.tv_fps_status);
        tvDroppedFrames = findViewById(R.id.tv_dropped_frames);
        tvMonitorStatus = findViewById(R.id.tv_monitor_status);
        tvLogOutput = findViewById(R.id.tv_log_output);
        scrollLog = findViewById(R.id.scroll_log);
        
        btnStartMonitor = findViewById(R.id.btn_start_monitor);
        btnStopMonitor = findViewById(R.id.btn_stop_monitor);
        btnSimulateJank = findViewById(R.id.btn_simulate_jank);
        btnSimulateANR = findViewById(R.id.btn_simulate_anr);
        btnClearLog = findViewById(R.id.btn_clear_log);
    }
    
    private void initSDK() {
        appendLog("初始化性能监控SDK...");
        
        // 初始化SDK
        PerformanceMonitor.init(getApplication())
            .setFPSSampleInterval(1000) // 1秒采样一次
            .setFPSCallback(new FPSMonitor.FPSCallback() {
                @Override
                public void onFPSUpdate(final FPSMonitor.FPSInfo fpsInfo) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updateFPSDisplay(fpsInfo);
                        }
                    });
                }
            })
            .setANRCallback(new ANRMonitor.ANRCallback() {
                @Override
                public void onANRDetected(final ANRMonitor.ANRInfo anrInfo) {
                    // 回调已在主线程执行，直接处理
                    handleANRDetected(anrInfo);
                }
            })
            .enableFPSMonitor(true)
            .enableANRMonitor(true);
        
        appendLog("SDK初始化完成");
    }
    
    private void setupListeners() {
        // 启动监控
        btnStartMonitor.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startMonitoring();
            }
        });
        
        // 停止监控
        btnStopMonitor.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopMonitoring();
            }
        });
        
        // 模拟卡顿
        btnSimulateJank.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                simulateJank();
            }
        });
        
        // 模拟ANR
        btnSimulateANR.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                simulateANR();
            }
        });
        
        // 清空日志
        btnClearLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                clearLog();
            }
        });
    }
    
    /**
     * 启动监控
     */
    private void startMonitoring() {
        appendLog("┌─────────────────────────────────────┐");
        appendLog("│ 启动性能监控                         │");
        appendLog("├─────────────────────────────────────┤");
        appendLog("│ ✓ FPS监控 (Choreographer方案)       │");
        appendLog("│ ✓ ANR监控 - SIGQUIT信号捕获(Native) │");
        appendLog("│ ✓ ANR监控 - Watchdog备用方案(Java)  │");
        appendLog("└─────────────────────────────────────┘");
        PerformanceMonitor.get().start();
        updateMonitorStatus(true);
        appendLog("监控已启动!");
    }
    
    /**
     * 停止监控
     */
    private void stopMonitoring() {
        appendLog("停止性能监控...");
        PerformanceMonitor.get().stop();
        updateMonitorStatus(false);
        tvFpsValue.setText("--");
        tvFpsStatus.setText("未监控");
        tvFpsStatus.setTextColor(Color.GRAY);
        tvDroppedFrames.setText("丢帧: --");
        appendLog("监控已停止");
    }
    
    /**
     * 更新FPS显示
     */
    private void updateFPSDisplay(FPSMonitor.FPSInfo fpsInfo) {
        // 更新FPS值
        tvFpsValue.setText(String.format(Locale.getDefault(), "%.1f", fpsInfo.fps));
        
        // 更新状态颜色
        if (fpsInfo.fps >= 55) {
            tvFpsStatus.setText("流畅");
            tvFpsStatus.setTextColor(Color.parseColor("#4CAF50")); // 绿色
        } else if (fpsInfo.fps >= 40) {
            tvFpsStatus.setText("轻微卡顿");
            tvFpsStatus.setTextColor(Color.parseColor("#FF9800")); // 橙色
        } else {
            tvFpsStatus.setText("严重卡顿");
            tvFpsStatus.setTextColor(Color.parseColor("#F44336")); // 红色
        }
        
        // 更新丢帧数
        tvDroppedFrames.setText(String.format(Locale.getDefault(), 
            "丢帧: %d", fpsInfo.droppedFrames));
        
        // 记录日志
        if (fpsInfo.droppedFrames > 0) {
            appendLog(String.format("FPS: %.1f, 丢帧: %d", 
                fpsInfo.fps, fpsInfo.droppedFrames));
        }
    }
    
    /**
     * 更新监控状态显示
     */
    private void updateMonitorStatus(boolean isRunning) {
        if (isRunning) {
            tvMonitorStatus.setText("● 监控中");
            tvMonitorStatus.setTextColor(Color.parseColor("#4CAF50"));
            btnStartMonitor.setEnabled(false);
            btnStopMonitor.setEnabled(true);
        } else {
            tvMonitorStatus.setText("○ 已停止");
            tvMonitorStatus.setTextColor(Color.GRAY);
            btnStartMonitor.setEnabled(true);
            btnStopMonitor.setEnabled(false);
        }
    }
    
    /**
     * 模拟卡顿（主线程执行耗时操作）
     */
    private void simulateJank() {
        appendLog("模拟卡顿: 主线程休眠200ms...");
        btnSimulateJank.setEnabled(false);
        
        // 在主线程执行耗时操作，模拟卡顿
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                // 模拟耗时操作
                SystemClock.sleep(200);
                
                appendLog("卡顿模拟完成");
                btnSimulateJank.setEnabled(true);
            }
        });
    }
    
    /**
     * 模拟ANR（主线程执行长时间阻塞操作）
     * 警告：这会导致应用无响应！
     */
    private void simulateANR() {
        appendLog("");
        appendLog("⚠️ 模拟ANR: 主线程阻塞5.5秒");
        appendLog("点击屏幕可触发系统ANR对话框");
        
        btnSimulateANR.setEnabled(false);
        
        // 延迟执行，让日志先显示
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                // 阻塞5.5秒，刚好触发ANR检测
                Log.w(TAG, "Starting ANR simulation - blocking main thread");
                long startTime = System.currentTimeMillis();
                SystemClock.sleep(5500);
                long duration = System.currentTimeMillis() - startTime;
                Log.w(TAG, "ANR simulation completed after " + duration + "ms");
                
                appendLog("ANR模拟完成，阻塞时长: " + duration + "ms");
                btnSimulateANR.setEnabled(true);
            }
        }, 100);
    }
    
    /**
     * 处理ANR检测事件
     */
    private void handleANRDetected(ANRMonitor.ANRInfo anrInfo) {
        appendLog("");
        appendLog("┌─────────────────────────────────────┐");
        appendLog("│ 🚨 ANR 检测到!                        │");
        appendLog("├─────────────────────────────────────┤");
        appendLog("│ 时间: " + anrInfo.timestampStr);
        appendLog("│ 检测方式: " + anrInfo.source);
        appendLog("│ 包名: " + anrInfo.packageName);
        appendLog("├─────────────────────────────────────┤");
        appendLog("│ 堆栈信息:");
        // 截取堆栈前10行
        String[] lines = anrInfo.stackTrace.split("\n");
        for (int i = 0; i < Math.min(10, lines.length); i++) {
            appendLog("│   " + lines[i]);
        }
        if (lines.length > 10) {
            appendLog("│   ... (共" + lines.length + "行)");
        }
        appendLog("└─────────────────────────────────────┘");
        appendLog("");
    }
    
    /**
     * 添加日志
     */
    private void appendLog(String message) {
        String timestamp = new SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            .format(new Date());
        logBuilder.append("[").append(timestamp).append("] ").append(message).append("\n");
        tvLogOutput.setText(logBuilder.toString());
        
        // 滚动到底部
        scrollLog.post(new Runnable() {
            @Override
            public void run() {
                scrollLog.fullScroll(ScrollView.FOCUS_DOWN);
            }
        });
        
        Log.d(TAG, message);
    }
    
    /**
     * 清空日志
     */
    private void clearLog() {
        logBuilder.setLength(0);
        tvLogOutput.setText("");
    }
    
    @Override
    protected void onDestroy() {
        super.onDestroy();
        // 停止监控
        if (PerformanceMonitor.get().isStarted()) {
            PerformanceMonitor.get().stop();
        }
    }
}
