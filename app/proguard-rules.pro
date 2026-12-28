# Sosia Release R8 / ProGuard Configuration
# Preserves only reflection-bound Firestore data models and deobfuscation metadata
# so R8 can maximize DEX shrinking and obfuscation across app & library code.

# Keep shrinking and identifier obfuscation active for Google Play DEX checks while
# skipping expensive multi-pass whole-program optimization that causes cloud bundler timeouts.
-dontoptimize

# Keep line numbers for Google Play Console crash deobfuscation (with bundled mapping.txt)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Required by Cloud Firestore CustomClassMapper for generic fields (List<String>, List<Double>, Map<String, String>)
# and runtime annotations (@DocumentId, @ServerTimestamp, @IgnoreExtraProperties, @PropertyName)
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Keep all Firestore model classes annotated with @androidx.annotation.Keep and their reflective members
-keep @androidx.annotation.Keep class * {
    *;
}
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.ServerTimestamp *;
    @com.google.firebase.firestore.PropertyName *;
}

# WorkManager & RoomDatabase reflective instantiation (R8 full mode strips <init>() unless kept explicitly)
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class androidx.work.impl.WorkDatabase_Impl {
    <init>();
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.InputMerger {
    public <init>();
}
-keep class * extends androidx.startup.Initializer {
    public <init>();
}

# Jetpack Credential Manager reflective provider instantiation
-keep class * implements androidx.credentials.CredentialProvider {
    public <init>(android.content.Context);
}

# MediaPipe Tasks Vision & LiteRT JNI bindings
-keep class com.google.mediapipe.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.ai.edge.litert.**
-dontwarn com.google.flogger.**


