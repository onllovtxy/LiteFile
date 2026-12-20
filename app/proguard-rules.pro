# Keep enum constants used with SharedPreferences (valueOf / name)
-keepclassmembers enum com.dualpanefm.app.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
