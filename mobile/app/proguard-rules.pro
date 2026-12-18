# Keep shared-client DTOs and Jackson field annotations intact when shrinking release APKs
-keep class com.linguaoptima.client.dto.** { *; }
-keep class com.linguaoptima.client.model.enums.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
