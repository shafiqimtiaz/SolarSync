# R8 full-mode rules for SolarSync. Room, Hilt/Dagger, Glance, Navigation and Compose ship their own
# consumer rules; the manifest components are kept by AAPT2. Nothing here relies on reflection.

# Readable crash traces from release builds (mapping.txt is written to build/outputs/mapping/release).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
