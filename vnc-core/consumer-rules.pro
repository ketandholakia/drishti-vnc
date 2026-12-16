# JNI reaches these by name; R8 must not rename them.
-keep class com.vittix.drishtivnc.core.NativeVnc { *; }
-keep interface com.vittix.drishtivnc.core.NativeCallbacks { *; }
