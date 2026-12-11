# Keep default rules; kotlinx.serialization ships its own consumer rules.

# ML Kit GenAI Prompt API (Gemini Nano): its internals are looked up reflectively; without these
# Generation.getClient() fails with a NullPointerException in minified builds.
-keep class com.google.mlkit.genai.** { *; }
-keep class com.google.android.gms.internal.mlkit_genai_** { *; }
-keep class com.google.mlkit.common.** { *; }
