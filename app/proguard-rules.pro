# Keep enum constants used with SharedPreferences (valueOf / name)
-keepclassmembers enum com.dualpanefm.app.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Shizuku UserService and generated AIDL Stub classes
-keep class com.dualpanefm.app.shizuku.** { *; }
-keep interface com.dualpanefm.app.shizuku.** { *; }
-keepclassmembers class * extends com.dualpanefm.app.shizuku.IShizukuFileService$Stub {
    public <init>(...);
}
