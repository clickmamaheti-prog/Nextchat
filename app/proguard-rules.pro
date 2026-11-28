# Keep Moshi @JsonClass generated adapters and models
-keepclassmembers class * {
    @com.squareup.moshi.* <fields>;
}
-keep class com.example.data.local.** { *; }

# Keep Kotlin Serialization / Coroutines / OkHttp clean
-dontwarn okhttp3.**
-dontwarn okio.**
