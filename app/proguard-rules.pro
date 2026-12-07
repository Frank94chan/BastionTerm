# BastionTerm Release R8 Rules (Android 16+ / API 36+, compileSdk 37)
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations

# Kotlinx Serialization (覆盖全工程 @Serializable 模型)
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class **$$serializer { *; }
-keepclassmembers class ** {
    *** Companion;
}
-keepclasseswithmembers class * {
    @kotlinx.serialization.Serializable <methods>;
    kotlinx.serialization.KSerializer serializer(...);
}

# mwiede JSch (精确保留反射动态实例化的加解密/HMAC/KEX/签名/通道类，允许裁剪 windowsapi 等桌面类)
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

# BouncyCastle (精确保留 OpenSSH / PKCS#1 / PKCS#8 / PEM / Argon2 所依赖的 Provider 与算法家族)
-keep class org.bouncycastle.jce.provider.BouncyCastleProvider { *; }
-keep class org.bouncycastle.jcajce.provider.util.AlgorithmProvider { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.RSA* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.rsa.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.EC* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.ec.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.EdEC* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.edec.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.DSA* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.dsa.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.DH* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.dh.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.X509* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.x509.** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.MD5* { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA1* { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA256* { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA384* { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA512* { *; }
-keep class org.bouncycastle.jcajce.provider.digest.Blake2* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.AES* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.DES* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.DESede* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.ChaCha* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.Poly1305* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.PBE* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.OpenSSLPBKDF* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.ARGON2* { *; }
-keep class org.bouncycastle.crypto.generators.Argon2BytesGenerator { *; }
-keep class org.bouncycastle.crypto.util.OpenSSH* { *; }
-keep class org.bouncycastle.openssl.** { *; }
-keep class org.bouncycastle.pkcs.** { *; }
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.bouncycastle.pqc.**
-dontwarn javax.naming.**

# SQLCipher & Room
-keep class net.zetetic.database.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Security Hardening: strip verbose/debug logs from Release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}
