@echo off
"C:\\Users\\hzy\\AppData\\Local\\Android\\Sdk\\cmake\\4.1.2\\bin\\cmake.exe" ^
  "-HC:\\Users\\hzy\\Desktop\\MyDemo\\performance-monitor-sdk\\src\\main\\cpp" ^
  "-DCMAKE_SYSTEM_NAME=Android" ^
  "-DCMAKE_EXPORT_COMPILE_COMMANDS=ON" ^
  "-DCMAKE_SYSTEM_VERSION=24" ^
  "-DANDROID_PLATFORM=android-24" ^
  "-DANDROID_ABI=x86_64" ^
  "-DCMAKE_ANDROID_ARCH_ABI=x86_64" ^
  "-DANDROID_NDK=C:\\Users\\hzy\\AppData\\Local\\Android\\Sdk\\ndk\\27.0.12077973" ^
  "-DCMAKE_ANDROID_NDK=C:\\Users\\hzy\\AppData\\Local\\Android\\Sdk\\ndk\\27.0.12077973" ^
  "-DCMAKE_TOOLCHAIN_FILE=C:\\Users\\hzy\\AppData\\Local\\Android\\Sdk\\ndk\\27.0.12077973\\build\\cmake\\android.toolchain.cmake" ^
  "-DCMAKE_MAKE_PROGRAM=C:\\Users\\hzy\\AppData\\Local\\Android\\Sdk\\cmake\\4.1.2\\bin\\ninja.exe" ^
  "-DCMAKE_LIBRARY_OUTPUT_DIRECTORY=C:\\Users\\hzy\\Desktop\\MyDemo\\performance-monitor-sdk\\build\\intermediates\\cxx\\Debug\\102m6b6w\\obj\\x86_64" ^
  "-DCMAKE_RUNTIME_OUTPUT_DIRECTORY=C:\\Users\\hzy\\Desktop\\MyDemo\\performance-monitor-sdk\\build\\intermediates\\cxx\\Debug\\102m6b6w\\obj\\x86_64" ^
  "-DCMAKE_BUILD_TYPE=Debug" ^
  "-BC:\\Users\\hzy\\Desktop\\MyDemo\\performance-monitor-sdk\\.cxx\\Debug\\102m6b6w\\x86_64" ^
  -GNinja
