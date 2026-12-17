# ProGuard rules for DropRoute
-keepattributes *Annotation*
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
