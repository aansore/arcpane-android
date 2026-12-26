-optimizationpasses 3

# Keep ArcPane Android components and JNI native methods
-keep class dev.arcpane.files.vfs.root.ArcPaneRootService { *; }
-keep class dev.arcpane.files.transfer.TransferService { *; }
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

# SMBJ + MBassador + targeted BouncyCastle lightweight crypto (avoids bundling ~4,000 unused PQC/JCA classes)
-keep class net.engio.mbassy.** { *; }
-keepclassmembers class com.hierynomus.** {
    @net.engio.mbassy.listener.Handler *;
}
-keep class com.hierynomus.security.bc.** { *; }
-keep class com.hierynomus.smbj.event.** { *; }
-keep class com.hierynomus.msfscc.fileinformation.** { *; }
-keep class org.bouncycastle.crypto.digests.** { *; }
-keep class org.bouncycastle.crypto.macs.** { *; }
-keep class org.bouncycastle.crypto.engines.AESEngine { *; }
-keep class org.bouncycastle.crypto.engines.RC4Engine { *; }
-keep class org.bouncycastle.crypto.modes.GCMBlockCipher { *; }
-keep class org.bouncycastle.crypto.modes.CCMBlockCipher { *; }
-keep class org.bouncycastle.crypto.generators.KDFCounterBytesGenerator { *; }
-dontwarn com.hierynomus.**
-dontwarn net.engio.mbassy.**
-dontwarn org.bouncycastle.**

# JSch (mwiede fork uses reflection for SSH ciphers/KEX/hostkeys)
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**
-dontwarn com.jcraft.jzlib.**
-dontwarn org.newsclub.net.unix.**

# Archive & Network libraries (let R8 shrink unused classes)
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
-dontwarn androidx.media3.**
-dontwarn com.caverock.androidsvg.**
