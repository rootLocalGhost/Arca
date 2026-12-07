# Keep JNI native methods and models passed from Rust
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.arca.expressive.core.** { *; }
-keep class com.arca.expressive.storage.ShizukuUserService { *; }
-keep interface com.arca.expressive.IShizukuFileService { *; }
-keep class com.arca.expressive.IShizukuFileService$Stub { *; }

# Shizuku
-keep class rikka.shizuku.** { *; }
