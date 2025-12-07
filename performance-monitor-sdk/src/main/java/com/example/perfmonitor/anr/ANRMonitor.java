package com.example.perfmonitor.anr;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * ANR监控
 * 
 * 两种检测方式:
 * 1. SIGQUIT信号捕获 - 系统发生ANR时会发这个信号，我们在Native层拦截
 * 2. Watchdog - 往主线程post任务，超时没执行就是ANR
 * 
 * 两种方式同时运行，互为补充
 */
public class ANRMonitor {
    
    private static final String TAG = "ANRMonitor";
    
    private Application mApplication;
    private ANRCallback mCallback;
    private volatile boolean mIsRunning = false;
    private Handler mMainHandler;
    private ANRWatchdog mWatchdog;
    private boolean mNativeEnabled = false;
    
    // ANR traces文件路径
    private static final String ANR_TRACE_FILE = "/data/anr/traces.txt";
    
    // 加载native库
    static {
        try {
            System.loadLibrary("anr_monitor");
            Log.i(TAG, "Native library loaded successfully");
        } catch (UnsatisfiedLinkError e) {
            Log.e(TAG, "Failed to load native library: " + e.getMessage());
        }
    }
    
    public ANRMonitor(Application application) {
        this.mApplication = application;
        this.mMainHandler = new Handler(Looper.getMainLooper());
    }
    
    /**
     * 设置ANR回调
     */
    public void setCallback(ANRCallback callback) {
        this.mCallback = callback;
    }
    
    /**
     * 启动ANR监控
     */
    public void start() {
        if (mIsRunning) {
            Log.w(TAG, "ANR Monitor already running");
            return;
        }
        
        mIsRunning = true;
        
        // 1. 尝试启动Native层SIGQUIT信号处理器
        try {
            mNativeEnabled = nativeStartMonitor();
            if (mNativeEnabled) {
                Log.i(TAG, "ANR Monitor: SIGQUIT signal handler enabled (Native)");
            }
        } catch (UnsatisfiedLinkError e) {
            Log.w(TAG, "Native SIGQUIT handler not available: " + e.getMessage());
            mNativeEnabled = false;
        }
        
        // 2. 同时启动Watchdog监控（作为补充，确保能检测到模拟的ANR）
        startJavaMonitor();
        
        Log.i(TAG, "ANR Monitor started. Native SIGQUIT: " + mNativeEnabled + ", Watchdog: enabled");
    }
    
    /**
     * 停止ANR监控
     */
    public void stop() {
        if (!mIsRunning) {
            return;
        }
        
        mIsRunning = false;
        
        // 停止Native监控
        if (mNativeEnabled) {
            try {
                nativeStopMonitor();
            } catch (UnsatisfiedLinkError e) {
                // ignore
            }
        }
        
        // 停止Watchdog
        if (mWatchdog != null) {
            mWatchdog.stopMonitoring();
            mWatchdog = null;
        }
        
        Log.i(TAG, "ANR Monitor stopped");
    }
    
    /**
     * Java层Watchdog监控方案
     * 使用主线程Watchdog检测ANR（阻塞超过5秒）
     */
    private void startJavaMonitor() {
        Log.i(TAG, "Starting Watchdog ANR monitor (5s threshold)");
        mWatchdog = new ANRWatchdog(5000, new ANRWatchdog.ANRListener() {
            @Override
            public void onANRDetected(String stackTrace) {
                // 标记检测来源
                String source = mNativeEnabled ? "Watchdog (SIGQUIT also enabled)" : "Watchdog";
                handleANRDetected(stackTrace, source);
            }
        });
        mWatchdog.start();
    }
    
    /**
     * 从Native层调用，当收到SIGQUIT信号时触发
     * 注意：此方法从信号处理器中调用，需要signal-safe
     */
    @SuppressWarnings("unused") // Called from native code
    private void onSigquitReceived() {
        Log.w(TAG, "SIGQUIT signal received - ANR detected!");
        
        // 延迟一小段时间等待traces.txt生成
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    // ignore
                }
                
                // 收集ANR信息
                String mainThreadStack = getMainThreadStackTrace();
                String anrTraces = readANRTraces();
                
                handleANRDetected(mainThreadStack + "\n\n--- ANR Traces ---\n" + anrTraces, "SIGQUIT");
            }
        }).start();
    }
    
    /**
     * 处理ANR检测
     */
    private void handleANRDetected(final String stackTrace, final String source) {
        final ANRInfo anrInfo = new ANRInfo();
        anrInfo.timestamp = System.currentTimeMillis();
        anrInfo.timestampStr = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                .format(new Date(anrInfo.timestamp));
        anrInfo.stackTrace = stackTrace;
        anrInfo.source = source;
        anrInfo.packageName = mApplication.getPackageName();
        
        // 立即记录日志（在Watchdog线程）
        Log.e(TAG, "\n==================== ANR DETECTED ====================");
        Log.e(TAG, "Time: " + anrInfo.timestampStr);
        Log.e(TAG, "Source: " + anrInfo.source);
        Log.e(TAG, "Package: " + anrInfo.packageName);
        Log.e(TAG, "Stack:\n" + stackTrace.substring(0, Math.min(500, stackTrace.length())));
        Log.e(TAG, "======================================================\n");
        
        // 使用postAtFrontOfQueue确保回调优先执行
        mMainHandler.postAtFrontOfQueue(new Runnable() {
            @Override
            public void run() {
                Log.i(TAG, "ANR callback executing on main thread");
                if (mCallback != null) {
                    mCallback.onANRDetected(anrInfo);
                }
            }
        });
    }
    
    /**
     * 获取主线程堆栈
     */
    private String getMainThreadStackTrace() {
        StringBuilder sb = new StringBuilder();
        sb.append("Main Thread Stack Trace:\n");
        
        Thread mainThread = Looper.getMainLooper().getThread();
        StackTraceElement[] stackTrace = mainThread.getStackTrace();
        
        for (StackTraceElement element : stackTrace) {
            sb.append("\tat ").append(element.toString()).append("\n");
        }
        
        return sb.toString();
    }
    
    /**
     * 读取ANR traces文件
     */
    private String readANRTraces() {
        StringBuilder sb = new StringBuilder();
        File traceFile = new File(ANR_TRACE_FILE);
        
        if (!traceFile.exists() || !traceFile.canRead()) {
            return "Unable to read ANR traces file";
        }
        
        try {
            BufferedReader reader = new BufferedReader(new FileReader(traceFile));
            String line;
            int lineCount = 0;
            // 只读取前200行
            while ((line = reader.readLine()) != null && lineCount < 200) {
                sb.append(line).append("\n");
                lineCount++;
            }
            reader.close();
        } catch (Exception e) {
            sb.append("Error reading traces: ").append(e.getMessage());
        }
        
        return sb.toString();
    }
    
    // Native methods
    private native boolean nativeStartMonitor();
    private native void nativeStopMonitor();
    
    /**
     * ANR信息
     */
    public static class ANRInfo {
        /** 发生时间戳 */
        public long timestamp;
        /** 时间字符串 */
        public String timestampStr;
        /** 堆栈信息 */
        public String stackTrace;
        /** 检测来源（SIGQUIT/Watchdog） */
        public String source;
        /** 包名 */
        public String packageName;
        
        @Override
        public String toString() {
            return String.format("ANRInfo{time=%s, source=%s, package=%s}\nStack:\n%s",
                    timestampStr, source, packageName, stackTrace);
        }
    }
    
    /**
     * ANR回调接口
     */
    public interface ANRCallback {
        /**
         * ANR检测回调
         * @param anrInfo ANR信息
         */
        void onANRDetected(ANRInfo anrInfo);
    }
}
