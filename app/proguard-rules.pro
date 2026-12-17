# قواعد R8 لتطبيق OzTok

# نحذف كل سجلات Log من نسخة الإصدار حتى لا يتسرب أي شيء إلى logcat
# (قياس زمن الاستجابة OzTokLatency يعمل في نسخة debug فقط لهذا السبب)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}

# أسماء الأصناف المسلسلة (مسارات التنقل وبيانات Remote Config والسجل المحلي)
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class ** { *; }

# نحافظ على أرقام الأسطر لتقارير الأعطال (mapping.txt يحوّلها)
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
