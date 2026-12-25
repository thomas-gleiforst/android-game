# Enum names end up in saved games, best scores and settings (Game.name, map names, parts...).
# Keep them, so a later Play update can't rename them and lose a player's progress.
-keep enum com.thomasgleiforst.androidgame.** { *; }

# SignInLog.kt looks these up by name to log why a Play Games sign-in failed.
-keep class com.google.android.gms.internal.games_v2.zzay { *; }
-keep class com.google.android.gms.internal.games_v2.zzbq { *; }
-keep class com.google.android.gms.internal.games_v2.zzbr { *; }
-keep class com.google.android.gms.internal.games_v2.zzbv { *; }
