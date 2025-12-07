/*
 * ANR监控的Native部分
 * 
 * 主要就是注册一个SIGQUIT信号的处理器，系统检测到ANR会发这个信号
 * 收到信号后通过管道通知Java层
 * 
 * 注意信号处理器里不能乱调函数，只能用signal-safe的
 */

#include <jni.h>
#include <signal.h>
#include <pthread.h>
#include <unistd.h>
#include <string.h>
#include <errno.h>
#include <android/log.h>
#include <fcntl.h>

#define TAG "ANRMonitor-Native"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

// 全局变量
static JavaVM* g_jvm = nullptr;
static jobject g_monitor_obj = nullptr;
static jmethodID g_callback_method = nullptr;
static struct sigaction g_old_sigquit_handler;  // 保存原来的处理器，之后要恢复
static int g_pipe_fd[2] = {-1, -1};             // 管道，用来通知监控线程

// 监控线程
static pthread_t g_monitor_thread;
static volatile bool g_is_running = false;

// 信号处理器，收到SIGQUIT时会调用
static void sigquit_handler(int sig, siginfo_t* info, void* context) {
    LOGW("SIGQUIT signal received! (sig=%d)", sig);
    
    // 通过管道通知监控线程
    if (g_pipe_fd[1] >= 0) {
        char buf = '1';
        write(g_pipe_fd[1], &buf, 1);
    }
    
    // 调用原始处理器，让系统完成正常的ANR处理（生成traces.txt等）
    if (g_old_sigquit_handler.sa_sigaction != nullptr) {
        g_old_sigquit_handler.sa_sigaction(sig, info, context);
    } else if (g_old_sigquit_handler.sa_handler != SIG_DFL && 
               g_old_sigquit_handler.sa_handler != SIG_IGN) {
        g_old_sigquit_handler.sa_handler(sig);
    }
}

// 监控线程，等管道有消息就回调Java
static void* monitor_thread_func(void* arg) {
    LOGI("Monitor thread started");
    
    JNIEnv* env = nullptr;
    bool attached = false;
    
    // 获取JNIEnv
    if (g_jvm != nullptr) {
        int status = g_jvm->GetEnv((void**)&env, JNI_VERSION_1_6);
        if (status == JNI_EDETACHED) {
            if (g_jvm->AttachCurrentThread(&env, nullptr) == JNI_OK) {
                attached = true;
                LOGI("Thread attached to JVM");
            }
        }
    }
    
    while (g_is_running) {
        // 等待管道消息
        char buf;
        fd_set read_fds;
        struct timeval tv;
        
        FD_ZERO(&read_fds);
        FD_SET(g_pipe_fd[0], &read_fds);
        
        tv.tv_sec = 1;
        tv.tv_usec = 0;
        
        int ret = select(g_pipe_fd[0] + 1, &read_fds, nullptr, nullptr, &tv);
        
        if (ret > 0 && FD_ISSET(g_pipe_fd[0], &read_fds)) {
            if (read(g_pipe_fd[0], &buf, 1) > 0) {
                LOGW("Received SIGQUIT notification, calling Java callback");
                
                // 回调Java层
                if (env != nullptr && g_monitor_obj != nullptr && g_callback_method != nullptr) {
                    env->CallVoidMethod(g_monitor_obj, g_callback_method);
                    
                    // 检查异常
                    if (env->ExceptionCheck()) {
                        env->ExceptionDescribe();
                        env->ExceptionClear();
                    }
                }
            }
        }
    }
    
    // 分离线程
    if (attached && g_jvm != nullptr) {
        g_jvm->DetachCurrentThread();
        LOGI("Thread detached from JVM");
    }
    
    LOGI("Monitor thread exited");
    return nullptr;
}

extern "C" {

/**
 * JNI_OnLoad - 获取JavaVM引用
 */
JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void* reserved) {
    LOGI("JNI_OnLoad called");
    g_jvm = vm;
    return JNI_VERSION_1_6;
}

/**
 * 启动ANR监控
 */
JNIEXPORT jboolean JNICALL
Java_com_example_perfmonitor_anr_ANRMonitor_nativeStartMonitor(JNIEnv* env, jobject thiz) {
    LOGI("nativeStartMonitor called");
    
    if (g_is_running) {
        LOGW("Monitor already running");
        return JNI_TRUE;
    }
    
    // 保存全局引用
    g_monitor_obj = env->NewGlobalRef(thiz);
    
    // 获取回调方法ID
    jclass clazz = env->GetObjectClass(thiz);
    g_callback_method = env->GetMethodID(clazz, "onSigquitReceived", "()V");
    if (g_callback_method == nullptr) {
        LOGE("Failed to find callback method");
        env->DeleteGlobalRef(g_monitor_obj);
        g_monitor_obj = nullptr;
        return JNI_FALSE;
    }
    
    // 创建管道
    if (pipe(g_pipe_fd) < 0) {
        LOGE("Failed to create pipe: %s", strerror(errno));
        env->DeleteGlobalRef(g_monitor_obj);
        g_monitor_obj = nullptr;
        return JNI_FALSE;
    }
    
    // 设置管道为非阻塞
    fcntl(g_pipe_fd[0], F_SETFL, O_NONBLOCK);
    fcntl(g_pipe_fd[1], F_SETFL, O_NONBLOCK);
    
    // 启动监控线程
    g_is_running = true;
    if (pthread_create(&g_monitor_thread, nullptr, monitor_thread_func, nullptr) != 0) {
        LOGE("Failed to create monitor thread: %s", strerror(errno));
        close(g_pipe_fd[0]);
        close(g_pipe_fd[1]);
        g_pipe_fd[0] = g_pipe_fd[1] = -1;
        env->DeleteGlobalRef(g_monitor_obj);
        g_monitor_obj = nullptr;
        g_is_running = false;
        return JNI_FALSE;
    }
    
    // 注册SIGQUIT信号处理器
    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_sigaction = sigquit_handler;
    sa.sa_flags = SA_SIGINFO | SA_ONSTACK;
    sigemptyset(&sa.sa_mask);
    
    if (sigaction(SIGQUIT, &sa, &g_old_sigquit_handler) != 0) {
        LOGE("Failed to register SIGQUIT handler: %s", strerror(errno));
        g_is_running = false;
        pthread_join(g_monitor_thread, nullptr);
        close(g_pipe_fd[0]);
        close(g_pipe_fd[1]);
        g_pipe_fd[0] = g_pipe_fd[1] = -1;
        env->DeleteGlobalRef(g_monitor_obj);
        g_monitor_obj = nullptr;
        return JNI_FALSE;
    }
    
    LOGI("ANR Monitor started successfully with SIGQUIT handler");
    return JNI_TRUE;
}

/**
 * 停止ANR监控
 */
JNIEXPORT void JNICALL
Java_com_example_perfmonitor_anr_ANRMonitor_nativeStopMonitor(JNIEnv* env, jobject thiz) {
    LOGI("nativeStopMonitor called");
    
    if (!g_is_running) {
        LOGW("Monitor not running");
        return;
    }
    
    // 恢复原始信号处理器
    sigaction(SIGQUIT, &g_old_sigquit_handler, nullptr);
    
    // 停止监控线程
    g_is_running = false;
    
    // 写入管道唤醒线程
    if (g_pipe_fd[1] >= 0) {
        char buf = '0';
        write(g_pipe_fd[1], &buf, 1);
    }
    
    // 等待线程退出
    pthread_join(g_monitor_thread, nullptr);
    
    // 关闭管道
    if (g_pipe_fd[0] >= 0) {
        close(g_pipe_fd[0]);
        g_pipe_fd[0] = -1;
    }
    if (g_pipe_fd[1] >= 0) {
        close(g_pipe_fd[1]);
        g_pipe_fd[1] = -1;
    }
    
    // 释放全局引用
    if (g_monitor_obj != nullptr) {
        env->DeleteGlobalRef(g_monitor_obj);
        g_monitor_obj = nullptr;
    }
    
    g_callback_method = nullptr;
    
    LOGI("ANR Monitor stopped");
}

} // extern "C"
