# Keep zip4j classes used via reflection or internal crypto/header helpers
-keep class net.lingala.zip4j.** { *; }
-dontwarn net.lingala.zip4j.**

# Keep Kotlin coroutines metadata intact
-dontwarn kotlinx.coroutines.**

# Keep Compose / AndroidX AppCompat locale metadata service
-keep class androidx.appcompat.app.AppLocalesMetadataHolderService { *; }
