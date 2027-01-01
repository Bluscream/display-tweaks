# Shizuku.newProcess is reached by reflection (see ShizukuBackend).
-keep class rikka.shizuku.Shizuku { *; }
# Started by name in a shell process (see MirrorFilter).
-keep class io.github.bluscream.displaytweaks.color.MirrorHost { public static void main(java.lang.String[]); }
# Started by name in a shell process (see AdbAnswer.send).
-keep class io.github.bluscream.displaytweaks.adb.AdbAnswer { public static void main(java.lang.String[]); }
# Finds its network modules, logger and texts by name.
-keep class org.eclipse.paho.client.mqttv3.** { *; }
