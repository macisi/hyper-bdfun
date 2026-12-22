# R8 Full Mode 保留规则（android.enableR8.fullMode=true）

-keepattributes Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable,*Annotation*

-keep class top.yukonga.miuix.** { *; }
-keep class com.kyant.** { *; }
-keep class com.aritxonly.deadliner.** { *; }

# 金标 SharedView Kit 与一镜到底宿主桥接（AAR 内置 consumerProguardFiles 已保留 com.itgsa.animation.sharedview.* 等核心类）
-keep class com.aritxonly.bdfun.TeakOneTake { *; }
-keep class com.aritxonly.bdfun.TeakOneTake$CapturedCard { *; }

# JSON / 路由模型 / Bili 数据模型（含 R8 Full Mode 下字段与泛型签名保护）
-keep class com.aritxonly.bdfun.core.model.** { *; }
-keep class com.aritxonly.bdfun.core.navigation.** { *; }
-keep class com.aritxonly.bdfun.infra.bili.** { *; }
-keep class com.aritxonly.bdfun.data.** { *; }

# 弹幕引擎公开入口
-keep class com.bytedance.danmaku.render.engine.** { *; }

# Parcelable / Serializable 保护
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

-dontwarn org.json.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn coil3.**
-dontwarn androidx.media3.**
