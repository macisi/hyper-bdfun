# R8 Full Mode 保留规则（android.enableR8.fullMode=true）

-keepattributes Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable,*Annotation*

# 金标 SharedView Kit 与一镜到底宿主桥接（AAR 内置 consumerProguardFiles 已保留 com.itgsa.animation.sharedview.* 等核心类）
-keep class com.aritxonly.bdfun.TeakOneTake { *; }
-keep class com.aritxonly.bdfun.TeakOneTake$CapturedCard { *; }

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
-dontwarn io.github.suqi8.coui.**
