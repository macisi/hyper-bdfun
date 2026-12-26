# Media3 FLAC 音频扩展

`TeakAudioRenderersFactory` 直接构造 `LibflacAudioRenderer`，并用同一个
`DefaultAudioSink` 接入 PCM。Media3 优先把 `audio/flac` 映射到 libFLAC，
AAC 和 E-AC-3 仍映射到平台音频渲染器。若库不可用，扩展报告格式不受支持。
若扩展初始化或解码失败，控制器在原 DASH 清单中尝试一次标准 AAC 音轨。

Java 和 JNI 来自 [AndroidX Media 1.11.2](https://github.com/androidx/media/tree/c2ad13e8f34b72c4b4bf63bfa0af811e0f129e14/libraries/decoder_flac)。
Java 只引入渲染所需的五个类。渲染器名称供控制器识别错误，
非 FLAC 格式在检查 JNI 库之前返回不支持。
JNI 静态链接 [Xiph libFLAC 1.5.0](https://github.com/xiph/flac/releases/tag/1.5.0)。
APK 随附 Apache 2.0 与 Xiph 许可证。模块的 R8 consumer rules 保留 JNI
方法、回调和原生代码查找的两个构造器。

Google Maven 未发布这一版本的 FLAC 扩展。libFLAC 提供专用解码实现，
构建无需 FFmpeg 的 codec、util 和 resample 配置，也无需维护 FFmpeg 扩展的
JNI 与库版本组合。产物只有一个 281,080 字节的 `arm64-v8a/libflacJNI.so`，
C++ 运行库静态链接。四个 ELF LOAD 段均为 `0x4000` 对齐。

## 重编原生库

Android SDK 需安装 `ndk;27.1.12297006` 和 `cmake;3.22.1`。
脚本读取 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT`，校验 Xiph 发布包的 SHA-256，
并验证输出的 ABI 和 ELF 对齐。可用第一个参数指定输出路径。

```sh
bash tools/build-flac-extension.sh
python3 tools/test_16kb_alignment.py
bash ./gradlew :app:assembleDebug
python3 tools/check-16kb-alignment.py app/build/outputs/apk/debug/app-debug.apk
```

当前产物的 SHA-256 为 `dd4d6c1371327e80444f16e47f160d1ffb1d4cee49fb5853d92dfb3c02172845`。
常规 Gradle 和 GitHub Actions 构建直接打包随仓库分发的库，现有 APK 门禁同时检查 ZIP
偏移和 ELF 对齐，构建时无需 NDK、CMake 或下载 FLAC 源码。升级 Media3 时，
同步更新五个 Java 文件与脚本中的 JNI 提交，重编并核对 R8 规则及实机解码。
