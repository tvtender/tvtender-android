# kotlinx.serialization keeps its generated serializers.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class app.tvtender.tv.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
