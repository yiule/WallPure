# Room & WorkManager database implementations (prevent R8 full mode stripping <init> and impl methods)
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <fields>;
    <methods>;
}

# Keep kotlinx.serialization annotations, metadata, and generated serializers
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-dontnote kotlinx.serialization.AnnotationsKt
-keep,includedescriptorclasses class com.wallpure.app.data.model.** { *; }
-keep,includedescriptorclasses class com.wallpure.app.data.local.BookmarkEntry { *; }
-keep,includedescriptorclasses class com.wallpure.app.data.local.BookmarkEntry$* { *; }
-keep,includedescriptorclasses class com.wallpure.app.data.local.BookmarkEntry$$serializer { *; }
-keep,includedescriptorclasses class com.wallpure.app.util.TagSuggestion** { *; }
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Retrofit interface and Kotlin Continuation intact for reflection
-keep interface com.wallpure.app.data.remote.WallhavenApi { *; }
-keep class kotlin.coroutines.Continuation { *; }
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**

# Keep WorkManager Worker constructors
-keep class com.wallpure.app.service.AutoWallpaperWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
