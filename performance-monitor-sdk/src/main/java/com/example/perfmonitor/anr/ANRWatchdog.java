package com.example.perfmonitor.anr;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * ANR Watchdog
 * 
 * 原理很简单：开个子线程，每隔5秒往主线程post一个任务，
 * 如果任务一直没执行，说明主线程卡住了，就是ANR
 */
public class ANRWatchdog extends Thread {
    
    private static final String TAG = "ANRWatchdog";
    
    // ANR超时时间（毫秒）
    private final long mTimeout;
    
    // ANR监听器
    private final ANRListener mListener;
    
    // 主线程Handler
    private final Handler mMainHandler;
    
    // 运行标志
    private volatile boolean mIsRunning = true;
    
    // 检测标志
    private volatile boolean mCompleted = true;
    
    public ANRWatchdog(long timeout, ANRListener listener) {
        super("ANR-Watchdog");
        this.mTimeout = timeout;
        this.mListener = listener;
        this.mMainHandler = new Handler(Looper.getMainLooper());
    }
    
    @Override
    public void run() {
        Log.i(TAG, "ANR Watchdog started, timeout: " + mTimeout + "ms");
        
        while (mIsRunning && !isInterrupted()) {
            mCompleted = false;
            
            // 向主线程发送任务
            mMainHandler.post(new Runnable() {
                @Override
                public void run() {
                    mCompleted = true;
                }
            });
            
            try {
                // 等待指定时间
                Thread.sleep(mTimeout);
            } catch (InterruptedException e) {
                Log.i(TAG, "ANR Watchdog interrupted");
                break;
            }
            
            // 检查任务是否完成
            if (!mCompleted && mIsRunning) {
                Log.e(TAG, "!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!");
                Log.e(TAG, "!!! ANR DETECTED BY WATCHDOG !!!");
                Log.e(TAG, "!!! Main thread blocked > " + mTimeout + "ms !!!");
                Log.e(TAG, "!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!");
                
                // 收集主线程堆栈
                String stackTrace = collectMainThreadStack();
                
                if (mListener != null) {
                    Log.i(TAG, "Calling ANR listener...");
                    mListener.onANRDetected(stackTrace);
                    Log.i(TAG, "ANR listener called successfully");
                } else {
                    Log.w(TAG, "No ANR listener set!");
                }
            }
        }
        
        Log.i(TAG, "ANR Watchdog stopped");
    }
    
    /**
     * 停止监控
     */
    public void stopMonitoring() {
        mIsRunning = false;
        interrupt();
    }
    
    /**
     * 收集主线程堆栈
     */
    private String collectMainThreadStack() {
        StringBuilder sb = new StringBuilder();
        sb.append("ANR Watchdog Report\n");
        sb.append("===================\n\n");
        
        // 主线程堆栈
        Thread mainThread = Looper.getMainLooper().getThread();
        sb.append("Main Thread (").append(mainThread.getName())
          .append(") State: ").append(mainThread.getState()).append("\n\n");
        
        StackTraceElement[] stackTrace = mainThread.getStackTrace();
        for (StackTraceElement element : stackTrace) {
            sb.append("\tat ").append(element.toString()).append("\n");
        }
        
        sb.append("\n--- All Threads Snapshot ---\n\n");
        
        // 其他关键线程的堆栈
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread == mainThread) continue;
            
            // 只打印活跃的非守护线程
            if (thread.getState() != Thread.State.WAITING && 
                thread.getState() != Thread.State.TIMED_WAITING) {
                
                sb.append("Thread: ").append(thread.getName())
                  .append(" State: ").append(thread.getState()).append("\n");
                
                StackTraceElement[] trace = thread.getStackTrace();
                for (int i = 0; i < Math.min(trace.length, 5); i++) {
                    sb.append("\tat ").append(trace[i].toString()).append("\n");
                }
                sb.append("\n");
            }
        }
        
        return sb.toString();
    }
    
    /**
     * ANR监听接口
     */
    public interface ANRListener {
        void onANRDetected(String stackTrace);
    }
}
