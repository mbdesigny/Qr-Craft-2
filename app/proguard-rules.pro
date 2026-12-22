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

# ZXing Core (QR code generation)
-keep class com.google.zxing.qrcode.** { *; }
-keep class com.google.zxing.common.** { *; }
-keep class com.google.zxing.EncodeHintType { *; }
-keep class com.google.zxing.BarcodeFormat { *; }
-keep class com.google.zxing.qrcode.decoder.ErrorCorrectionLevel { *; }
-dontwarn com.google.zxing.**

# AndroidSVG (local SVG logo rendering)
-keep class com.caverock.androidsvg.** { *; }
-dontwarn com.caverock.androidsvg.**
