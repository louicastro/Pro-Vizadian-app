# Keep app components and ViewModel constructors invoked reflectively by AndroidX Lifecycle
-keep class io.github.artcraftandroid.provizadian.** { *; }
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn java.awt.**
