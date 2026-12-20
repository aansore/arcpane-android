# Keep ArcPane models, serialization, and Android components
-keep class dev.arcpane.files.vfs.remote.** { *; }
-keep class dev.arcpane.files.vfs.root.ArcPaneRootService { *; }
-keep class dev.arcpane.files.transfer.TransferService { *; }
-keep class dev.arcpane.files.data.** { *; }
-keep class dev.arcpane.files.terminal.** { *; }
-keep class dev.arcpane.files.terminal.NativePty {
    native <methods>;
    *;
}
-keepclasseswithmembernames class dev.arcpane.files.terminal.** {
    native <methods>;
}

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.arcpane.files.**$$serializer { *; }
-keepclassmembers class dev.arcpane.files.** {
    *** Companion;
}
-keepclasseswithmembers class dev.arcpane.files.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# libsu (Magisk / KernelSU / APatch)
-keep class com.topjohnwu.superuser.** { *; }
-dontwarn com.topjohnwu.superuser.**

# SMBJ + MBassador + BouncyCastle
-keep class com.hierynomus.** { *; }
-keep class net.engio.mbassy.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn com.hierynomus.**
-dontwarn net.engio.mbassy.**
-dontwarn org.bouncycastle.**

# JSch (mwiede fork)
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**
-dontwarn com.jcraft.jzlib.**
-dontwarn org.newsclub.net.unix.**

# Archive & Network libraries
-keep class org.apache.commons.compress.** { *; }
-keep class org.tukaani.xz.** { *; }
-keep class net.lingala.zip4j.** { *; }
-keep class com.github.junrar.** { *; }
-keep class org.apache.commons.net.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn net.lingala.zip4j.**
-dontwarn com.github.junrar.**
-dontwarn org.apache.commons.net.**
-dontwarn org.apache.commons.codec.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.**

# Optional desktop / JDK classes referenced by JVM libraries
-dontwarn org.ietf.jgss.**
-dontwarn javax.security.auth.kerberos.**
-dontwarn javax.security.sasl.**
-dontwarn javax.naming.**
-dontwarn java.lang.management.**
-dontwarn java.awt.**
-dontwarn javax.swing.**
-dontwarn com.sun.jna.**
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
