# R8 Full Mode 保留规则（android.enableR8.fullMode=true）

-keepattributes Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable,*Annotation*

-keep class top.yukonga.miuix.** { *; }
-keep class com.kyant.** { *; }
-keep class com.aritxonly.deadliner.** { *; }

# HyperOS 4 一镜到底反射调用 android.app.ActivityOptions.makeScaleUpDown
-keep class com.aritxonly.bdfun.TeakOneTake { *; }
-keep class com.aritxonly.bdfun.TeakOneTake$CapturedCard { *; }
-keepclassmembers class android.app.ActivityOptions {
    public static android.app.ActivityOptions makeScaleUpDown(...);
}

# JSON / 路由模型 / Bili 数据模型（含 R8 Full Mode 下字段与泛型签名保护）
-keep class com.aritxonly.bdfun.core.model.** { *; }
-keep class com.aritxonly.bdfun.core.navigation.** { *; }
-keep class com.aritxonly.bdfun.infra.bili.** { *; }
-keep class com.aritxonly.bdfun.data.ModelsKt { *; }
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

# OkHttp / Retrofit（如传递引入）防御性规则
-dontwarn retrofit2.**
-keepattributes Exceptions
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}

-dontwarn org.json.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn coil.**
-dontwarn androidx.media3.**
