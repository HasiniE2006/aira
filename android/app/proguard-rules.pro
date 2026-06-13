# AIRA ProGuard Rules (v19.6 "Absolute Optimization") 🛡️🧹🤖

# 1. Flutter Base Rules
-keep class io.flutter.app.** { *; }
-keep class io.flutter.plugin.** { *; }
-keep class io.flutter.util.** { *; }
-keep class io.flutter.view.** { *; }
-keep class io.flutter.** { *; }
-keep class io.flutter.plugins.** { *; }

# 2. Google ML Kit (Entity Extraction & Language ID)
# These prevent R8 from stripping the native-bridge classes required for Intelligence.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.ml.** { *; }
-keep class com.google.android.gms.tasks.** { *; }

# 3. Android WorkManager (Persistent Syncing)
-keep class androidx.work.** { *; }

# 4. Google Play Core (Ignore missing dynamic features)
-dontwarn com.google.android.play.core.**

# 5. SQLite & Database Helper
-keep class co.aira.app.ReminderDatabaseHelper { *; }

# 6. Optimization & Obfuscation
# We want to keep method names for native-bridge calls in MainActivity/AiraRepository
-keepclasseswithmembers class * {
    native <methods>;
}

# 🛠️ RELEASE LOG STRIPPING (Production Safety)
# This removes all Log.d and Log.v calls during the R8 optimization pass.
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}

# General shrinking optimizations
-optimizations !code/simplification/arithmetic,!field/*,!class/merging/*
-optimizationpasses 5
-allowaccessmodification
-dontpreverify
