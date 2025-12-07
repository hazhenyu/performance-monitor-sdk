package com.example.perfmonitor.fps;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Choreographer;

/**
 * FPS监控类
 * 
 * 通过Choreographer来监控帧率，原理是每次VSYNC信号来的时候会回调，
 * 统计一秒内回调多少次就知道FPS了。如果两帧之间间隔超过16.67ms就算丢帧。
 */
public class FPSMonitor {
    
    private static final String TAG = "FPSMonitor";
    
    private Choreographer mChoreographer;
    private Choreographer.FrameCallback mFrameCallback;
    
    private long mSampleIntervalMs = 1000;  // 采样间隔，默认1秒
    private int mFrameCount = 0;             // 帧计数
    private long mLastSampleTime = 0;        // 上次采样的时间
    private volatile float mCurrentFPS = 0;  // 当前FPS
    private volatile boolean mIsRunning = false;
    
    private FPSCallback mCallback;
    private Handler mMainHandler;
    
    // 丢帧相关
    private int mDroppedFrames = 0;
    private long mLastFrameTimeNanos = 0;
    private static final long FRAME_INTERVAL_NANOS = 16666666L;  // 16.67ms，对应60fps
    
    public FPSMonitor() {
        mMainHandler = new Handler(Looper.getMainLooper());
    }
    
    /**
     * 设置采样间隔
     * @param intervalMs 间隔毫秒数
     */
    public void setSampleInterval(long intervalMs) {
        this.mSampleIntervalMs = intervalMs;
    }
    
    /**
     * 设置FPS回调
     */
    public void setCallback(FPSCallback callback) {
        this.mCallback = callback;
    }
    
    /**
     * 启动FPS监控
     */
    public void start() {
        if (mIsRunning) {
            Log.w(TAG, "FPS Monitor already running");
            return;
        }
        
        mIsRunning = true;
        mFrameCount = 0;
        mDroppedFrames = 0;
        mLastSampleTime = System.currentTimeMillis();
        mLastFrameTimeNanos = System.nanoTime();
        
        // 在主线程初始化Choreographer
        mMainHandler.post(new Runnable() {
            @Override
            public void run() {
                mChoreographer = Choreographer.getInstance();
                initFrameCallback();
                mChoreographer.postFrameCallback(mFrameCallback);
                Log.i(TAG, "FPS Monitor started on main thread");
            }
        });
    }
    
    /**
     * 停止FPS监控
     */
    public void stop() {
        mIsRunning = false;
        
        mMainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (mChoreographer != null && mFrameCallback != null) {
                    mChoreographer.removeFrameCallback(mFrameCallback);
                }
                Log.i(TAG, "FPS Monitor stopped");
            }
        });
    }
    
    /**
     * 初始化帧回调
     */
    private void initFrameCallback() {
        mFrameCallback = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                if (!mIsRunning) {
                    return;
                }
                
                // 计算丢帧
                if (mLastFrameTimeNanos > 0) {
                    long frameDuration = frameTimeNanos - mLastFrameTimeNanos;
                    int droppedCount = (int) (frameDuration / FRAME_INTERVAL_NANOS) - 1;
                    if (droppedCount > 0) {
                        mDroppedFrames += droppedCount;
                    }
                }
                mLastFrameTimeNanos = frameTimeNanos;
                
                // 帧计数
                mFrameCount++;
                
                // 检查是否到达采样间隔
                long currentTime = System.currentTimeMillis();
                long elapsed = currentTime - mLastSampleTime;
                
                if (elapsed >= mSampleIntervalMs) {
                    // 计算FPS
                    mCurrentFPS = mFrameCount * 1000f / elapsed;
                    
                    // 创建FPS信息
                    final FPSInfo fpsInfo = new FPSInfo();
                    fpsInfo.fps = mCurrentFPS;
                    fpsInfo.frameCount = mFrameCount;
                    fpsInfo.droppedFrames = mDroppedFrames;
                    fpsInfo.sampleDurationMs = elapsed;
                    
                    Log.d(TAG, String.format("FPS: %.1f, Frames: %d, Dropped: %d", 
                            mCurrentFPS, mFrameCount, mDroppedFrames));
                    
                    // 回调
                    if (mCallback != null) {
                        mCallback.onFPSUpdate(fpsInfo);
                    }
                    
                    // 重置计数
                    mFrameCount = 0;
                    mDroppedFrames = 0;
                    mLastSampleTime = currentTime;
                }
                
                // 继续监控下一帧
                mChoreographer.postFrameCallback(this);
            }
        };
    }
    
    /**
     * 获取当前FPS
     */
    public float getCurrentFPS() {
        return mCurrentFPS;
    }
    
    /**
     * FPS信息
     */
    public static class FPSInfo {
        /** 当前FPS */
        public float fps;
        /** 采样期间的帧数 */
        public int frameCount;
        /** 丢帧数 */
        public int droppedFrames;
        /** 采样时长（毫秒） */
        public long sampleDurationMs;
        
        @Override
        public String toString() {
            return String.format("FPSInfo{fps=%.1f, frameCount=%d, droppedFrames=%d, duration=%dms}",
                    fps, frameCount, droppedFrames, sampleDurationMs);
        }
    }
    
    /**
     * FPS回调接口
     */
    public interface FPSCallback {
        /**
         * FPS更新回调
         * @param fpsInfo FPS信息
         */
        void onFPSUpdate(FPSInfo fpsInfo);
    }
}
