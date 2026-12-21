# التطبيق الأساسي ينشئ المحرك بالانعكاس
-keep class com.mmlab.supercontroller.feature.headeye.MediaPipeFaceEngine { <init>(); }
# MediaPipe يستدعي أصنافه من الكود الأصلي (JNI) ويقرأ protobuf بالانعكاس
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**
