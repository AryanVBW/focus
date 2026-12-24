# R8 rules for the release build.
#
# R8 already keeps the components named in AndroidManifest.xml and the custom views named in
# layouts (AAPT2 writes those rules), and AndroidX, Material, Room and coroutines ship their
# own consumer rules. Only what those don't cover is listed here.

# Readable stack traces in Play Console. Upload app/build/outputs/mapping/release/mapping.txt
# with each release so traces can be de-obfuscated.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Fragments named in res/navigation/mobile_navigation.xml are created from their class name.
-keep class com.aryanvbw.focus.** extends androidx.fragment.app.Fragment {
    public <init>();
}

# Release builds carry no debug or verbose logging: isLoggable() reads as false, so the
# guard's debug traces are removed, and any v/d call left over is dropped.
-assumevalues class android.util.Log {
    public static boolean isLoggable(java.lang.String, int) return false;
}
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
