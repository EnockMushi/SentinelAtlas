# MapLibre ships its own consumer rules. Keep these as a safety net for the
# preview globe build and JNI entry points.
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**

# Vendored SGP4 code is called directly, but keep it readable in crash reports.
-keepnames class com.neosensory.tlepredictionengine.** { *; }
