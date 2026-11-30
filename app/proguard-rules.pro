# Preserve line numbers for crash reporting & debugging
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod

# Keep Firestore data model POJOs used with DocumentSnapshot.toObject() reflection
-keep class com.example.model.** { *; }
-keepclassmembers class com.example.model.** {
    public <init>(...);
    public <methods>;
    public <fields>;
}
