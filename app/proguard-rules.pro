# Keep Solana Mobile / Seeker Connect / MWA classes resolved reflectively at runtime
-keep class com.solana.mobilewalletadapter.** { *; }
-keep class com.solanamobile.** { *; }
-keep class com.funkatronics.** { *; }

# Keep kotlinx.serialization generated serializers and models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.exitplan.mobile.**$$serializer { *; }
-keepclassmembers class app.exitplan.mobile.** {
    *** Companion;
}
-keepclasseswithmembers class app.exitplan.mobile.** {
    kotlinx.serialization.KSerializer serializer(...);
}
