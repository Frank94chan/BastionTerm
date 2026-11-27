# Consumer ProGuard / R8 rules for :core:network (mwiede JSch SSH/SFTP/PortForwarding)
-keep class com.jcraft.jsch.jce.** { *; }
-keep class com.jcraft.jsch.bc.** { *; }
-keep class com.jcraft.jsch.juz.** { *; }
-keep class com.jcraft.jsch.jzlib.** { *; }
-keep class com.jcraft.jsch.asn1.** { *; }
-keep class * implements com.jcraft.jsch.Cipher { *; }
-keep class * implements com.jcraft.jsch.MAC { *; }
-keep class * implements com.jcraft.jsch.KeyExchange { *; }
-keep class * implements com.jcraft.jsch.Signature { *; }
-keep class * implements com.jcraft.jsch.HASH { *; }
-keep class * implements com.jcraft.jsch.DH { *; }
-keep class * implements com.jcraft.jsch.Random { *; }
-keep class * implements com.jcraft.jsch.PBKDF { *; }
-keep class * implements com.jcraft.jsch.Compression { *; }
-keep class * extends com.jcraft.jsch.Channel { *; }
-keepclassmembers class com.jcraft.jsch.Channel {
    volatile int connectTimeout;
}
-keep class * extends com.jcraft.jsch.KeyPair { *; }
-keep class com.jcraft.jsch.UserAuth* { *; }
-keep class com.jcraft.jsch.KnownHosts* { *; }
-dontwarn com.jcraft.jsch.windowsapi.**
-dontwarn com.jcraft.jsch.jgss.**
-dontwarn org.ietf.jgss.**
