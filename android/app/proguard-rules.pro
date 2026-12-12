# OkHttp, kotlinx-serialization-json (used without the compiler plugin) and coroutines ship
# their own consumer rules. Keep line numbers for readable crash reports.
-keepattributes SourceFile,LineNumberTable
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
