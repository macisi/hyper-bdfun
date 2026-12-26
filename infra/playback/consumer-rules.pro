# Media3 1.11.2 libFLAC JNI 的符号名、读回调和 FindClass/GetMethodID 入口。
# 渲染器由 TeakAudioRenderersFactory 直接构造，无需反射保留规则。
-keep,includedescriptorclasses class androidx.media3.decoder.flac.FlacDecoderJni {
    native <methods>;
    int read(java.nio.ByteBuffer);
}
-keep class androidx.media3.extractor.FlacStreamMetadata {
    <init>(int,int,int,int,int,int,int,long,java.util.ArrayList,java.util.ArrayList);
}
-keep class androidx.media3.extractor.metadata.flac.PictureFrame {
    <init>(int,java.lang.String,java.lang.String,int,int,int,int,byte[]);
}
