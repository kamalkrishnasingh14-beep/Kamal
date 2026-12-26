# PaisaFlow ProGuard / R8 rules
-keepattributes SourceFile,LineNumberTable
-keep class com.paisaflow.app.data.model.** { *; }
-keep class com.paisaflow.app.data.security.** { *; }
-keep class com.paisaflow.app.data.sms.SmsBroadcastReceiver { *; }
-keep class com.paisaflow.app.PaisaFlowApp { *; }
-keep class com.paisaflow.app.MainActivity { *; }
-keep class androidx.biometric.** { *; }
-dontwarn kotlin.jvm.internal.**
