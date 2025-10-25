# ProGuard rules for Satyadarshini (empty for now)
# Keep Compose runtime metadata
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Keep data classes and models
-keep class com.satyadarshini.app.data.** { *; }
-keep class com.satyadarshini.app.network.** { *; }

# Keep service classes (important for accessibility service)
-keep class com.satyadarshini.app.services.** { *; }

# Keep enum classes
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Parcelable implementations
-keep class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

# Obfuscate everything else aggressively
-overloadaggressively
-repackageclasses ''
-allowaccessmodification
