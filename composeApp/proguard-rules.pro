# DSMgr Android Release R8 rules
# Libraries (Compose, Ktor, OkHttp, Kotlinx Serialization, Koin, Coil, AndroidX SQLite/Core)
# already bundle their own consumer ProGuard rules; keep only app-specific rules here.

# Preserve source file names and line numbers for deobfuscated crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
