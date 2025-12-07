# CMakeLists.txt for ANR Monitor Native Library

cmake_minimum_required(VERSION 4.1.2)

project("anr_monitor")

# 添加native库
add_library(
    anr_monitor
    SHARED
    anr_monitor.cpp
)

# 查找log库
find_library(
    log-lib
    log
)

# 链接库
target_link_libraries(
    anr_monitor
    ${log-lib}
)
