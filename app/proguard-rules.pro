# Reglas ProGuard / R8 para TasasCUP con minificación y optimización agresiva

-allowaccessmodification
-repackageclasses 'o'
-renamesourcefileattribute T

# Eliminar logs de depuración en compilaciones minificadas
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Navegación tipada y modelos kotlinx.serialization
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
}
-keep,includedescriptorclasses class com.example.ui.**Route* { *; }
-keep,includedescriptorclasses class **$serializer { *; }
-keepclassmembers class * {
    public static kotlinx.serialization.KSerializer serializer();
}

# Componentes Android declarados en AndroidManifest (Activity, Widget Receiver, Worker, Application)
-keep class com.example.TasasCupApplication { *; }
-keep class com.example.MainActivity { *; }
-keep class com.example.widget.TasasWidgetReceiver { *; }
-keep class com.example.widget.RefreshWidgetAction { *; }
-keep class com.example.widget.CycleCurrencyAction { *; }
-keep class com.example.worker.SyncRatesWorker { *; }

# Reglas defensivas para Room y entidades
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *

# Evitar warnings de dependencias opcionales de OkHttp / Jsoup / AndroidX
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
