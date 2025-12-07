package com.example.perfmonitor;

import android.app.Application;
import android.util.Log;

import com.example.perfmonitor.anr.ANRMonitor;
import com.example.perfmonitor.fps.FPSMonitor;

/**
 * 性能监控SDK的入口类
 * 
 * 主要功能:
 * - FPS监控: 基于Choreographer实现
 * - ANR监控: SIGQUIT信号 + Watchdog双重检测
 * 
 * 用法:
 * PerformanceMonitor.init(app).setFPSCallback(...).start();
 */
public class PerformanceMonitor {
    
    private static final String TAG = "PerformanceMonitor";
    
    private static volatile PerformanceMonitor sInstance;
    private Application mApplication;
    private boolean mIsStarted = false;
    
    // 监控模块
    private FPSMonitor mFPSMonitor;
    private ANRMonitor mANRMonitor;
    
    // 配置项
    private Config mConfig;
    
    private PerformanceMonitor() {
        mConfig = new Config();
    }
    
    /**
     * 初始化SDK
     * @param application Application实例
     * @return SDK实例
     */
    public static PerformanceMonitor init(Application application) {
        if (sInstance == null) {
            synchronized (PerformanceMonitor.class) {
                if (sInstance == null) {
                    sInstance = new PerformanceMonitor();
                    sInstance.mApplication = application;
                    Log.i(TAG, "PerformanceMonitor SDK initialized");
                }
            }
        }
        return sInstance;
    }
    
    /**
     * 获取SDK实例
     * @return SDK实例
     */
    public static PerformanceMonitor get() {
        if (sInstance == null) {
            throw new IllegalStateException("PerformanceMonitor not initialized. Call init() first.");
        }
        return sInstance;
    }
    
    /**
     * 设置FPS监控回调
     */
    public PerformanceMonitor setFPSCallback(FPSMonitor.FPSCallback callback) {
        mConfig.fpsCallback = callback;
        return this;
    }
    
    /**
     * 设置ANR监控回调
     */
    public PerformanceMonitor setANRCallback(ANRMonitor.ANRCallback callback) {
        mConfig.anrCallback = callback;
        return this;
    }
    
    /**
     * 设置FPS采样间隔（毫秒）
     */
    public PerformanceMonitor setFPSSampleInterval(long intervalMs) {
        mConfig.fpsSampleIntervalMs = intervalMs;
        return this;
    }
    
    /**
     * 启用/禁用FPS监控
     */
    public PerformanceMonitor enableFPSMonitor(boolean enable) {
        mConfig.enableFPS = enable;
        return this;
    }
    
    /**
     * 启用/禁用ANR监控
     */
    public PerformanceMonitor enableANRMonitor(boolean enable) {
        mConfig.enableANR = enable;
        return this;
    }
    
    /**
     * 启动所有已启用的监控
     */
    public void start() {
        if (mIsStarted) {
            Log.w(TAG, "PerformanceMonitor already started");
            return;
        }
        
        mIsStarted = true;
        Log.i(TAG, "PerformanceMonitor starting...");
        
        // 启动FPS监控
        if (mConfig.enableFPS) {
            startFPSMonitor();
        }
        
        // 启动ANR监控
        if (mConfig.enableANR) {
            startANRMonitor();
        }
        
        Log.i(TAG, "PerformanceMonitor started successfully");
    }
    
    /**
     * 停止所有监控
     */
    public void stop() {
        if (!mIsStarted) {
            return;
        }
        
        mIsStarted = false;
        Log.i(TAG, "PerformanceMonitor stopping...");
        
        stopFPSMonitor();
        stopANRMonitor();
        
        Log.i(TAG, "PerformanceMonitor stopped");
    }
    
    /**
     * 启动FPS监控
     */
    public void startFPSMonitor() {
        if (mFPSMonitor == null) {
            mFPSMonitor = new FPSMonitor();
        }
        mFPSMonitor.setSampleInterval(mConfig.fpsSampleIntervalMs);
        mFPSMonitor.setCallback(mConfig.fpsCallback);
        mFPSMonitor.start();
        Log.i(TAG, "FPS Monitor started");
    }
    
    /**
     * 停止FPS监控
     */
    public void stopFPSMonitor() {
        if (mFPSMonitor != null) {
            mFPSMonitor.stop();
            Log.i(TAG, "FPS Monitor stopped");
        }
    }
    
    /**
     * 启动ANR监控
     */
    public void startANRMonitor() {
        if (mANRMonitor == null) {
            mANRMonitor = new ANRMonitor(mApplication);
        }
        mANRMonitor.setCallback(mConfig.anrCallback);
        mANRMonitor.start();
        Log.i(TAG, "ANR Monitor started");
    }
    
    /**
     * 停止ANR监控
     */
    public void stopANRMonitor() {
        if (mANRMonitor != null) {
            mANRMonitor.stop();
            Log.i(TAG, "ANR Monitor stopped");
        }
    }
    
    /**
     * 获取当前FPS值
     */
    public float getCurrentFPS() {
        if (mFPSMonitor != null) {
            return mFPSMonitor.getCurrentFPS();
        }
        return 0;
    }
    
    /**
     * 是否已启动
     */
    public boolean isStarted() {
        return mIsStarted;
    }
    
    /**
     * 配置类
     */
    public static class Config {
        public boolean enableFPS = true;
        public boolean enableANR = true;
        public long fpsSampleIntervalMs = 1000; // 默认1秒采样一次
        public FPSMonitor.FPSCallback fpsCallback;
        public ANRMonitor.ANRCallback anrCallback;
    }
}
