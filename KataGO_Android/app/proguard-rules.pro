# JNI entry points are resolved by their exact symbol names
# (Java_com_chuishui_katago_engine_KataNative_*), so neither the class nor its
# native methods may be renamed or removed.
-keep class com.chuishui.katago.engine.KataNative { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# WorkManager instantiates workers reflectively by class name.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
