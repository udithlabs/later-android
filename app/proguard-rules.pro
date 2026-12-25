# later. release R8 rules (Compose + ViewModel keep defaults are provided by AndroidX)
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}
