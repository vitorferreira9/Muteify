# Keep kotlinx.serialization generated serializers (navigation routes, backup JSON).
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class ** { *** Companion; *** INSTANCE; kotlinx.serialization.KSerializer serializer(...); }

# NewPipeExtractor runs YouTube's player JavaScript with Rhino, which loads classes by name.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn org.mozilla.javascript.JavaToJSONConverters
-dontwarn javax.script.**
-dontwarn java.beans.**
-dontwarn jdk.dynalink.**
