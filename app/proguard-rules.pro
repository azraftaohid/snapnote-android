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
-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
-renamesourcefileattribute SourceFile

# Preserve Navigation 3 NavKey class names across R8 release builds.
# navigation3-runtime's NavKeySerializer serializes class names into saved state and restores them
# via Class.forName(); obfuscated names would throw ClassNotFoundException across app updates.
-keepnames class me.azraftaohid.snapnote.navigation.* implements androidx.navigation3.runtime.NavKey
