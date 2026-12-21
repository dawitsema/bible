# Preserve Firestore data models deserialized via reflection
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class com.example.data.cloud.CloudAiUsage { *; }
