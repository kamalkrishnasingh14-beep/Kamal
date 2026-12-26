# PaisaFlow ProGuard / R8 rules
-keepattributes SourceFile,LineNumberTable
-keep class com.paisaflow.app.data.model.** { *; }
-keep class com.paisaflow.app.data.security.** { *; }
-keep class com.paisaflow.app.data.sms.** { *; }
-keep class com.paisaflow.app.PaisaFlowApp { *; }
-keep class com.paisaflow.app.MainActivity { *; }
-keep class androidx.biometric.** { *; }
-keep class androidx.activity.result.** { *; }
-dontwarn kotlin.jvm.internal.**
