# Keep default rules; kotlinx.serialization ships its own consumer rules.

# ML Kit GenAI Prompt API (Gemini Nano): its internals are looked up reflectively; without these
# Generation.getClient() fails with a NullPointerException in minified builds.
-keep class com.google.mlkit.genai.** { *; }
-keep class com.google.android.gms.internal.mlkit_genai_** { *; }
-keep class com.google.mlkit.common.** { *; }

# ML Kit Entity Extraction: its component registrar is found reflectively (like ML Kit common above);
# without this, EntityExtraction.getClient() hits a NullPointerException in minified builds.
-keep class com.google.mlkit.nl.** { *; }
-keep class com.google.android.gms.internal.mlkit_entity_extraction.** { *; }
