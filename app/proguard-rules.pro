# M9: the release build shrinks unused code and resources but keeps every name, so crash traces stay readable.
-dontobfuscate

# Shizuku's newProcess is reached by reflection in ShizukuControl.
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn rikka.**

# Services and receivers the manifest names are kept by the manifest rules; the theme and widget JSON is read with org.json,
# which is part of Android and needs no rule.
