# Stash release rules. Keep this file short; every rule says why it exists.
# Room, Hilt, ML Kit and AndroidX ship their own consumer rules, so nothing for them is repeated here.

# Readable stack traces for release crashes: keep source file names and line numbers.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Generic signatures and inner-class info, used by reflection in some libraries (Hilt, Compose tooling).
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
