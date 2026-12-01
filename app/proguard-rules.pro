# Rules for release builds (R8 shrinking and obfuscation).
#
# Retrofit, OkHttp, Firebase, Hilt, Credential Manager and Coil ship their own consumer rules, so
# only what this app does by reflection is listed here.

# Readable crash stack traces in Play Console / Crashlytics (with the uploaded mapping file).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Gson reads these Google Books response models by field name (they have no @SerializedName),
# so R8 must not rename or remove their fields. Gson needs the generic signatures too.
-keepattributes Signature
-keepclassmembers class com.kaylakautai.inkle.model.Book { <fields>; }
-keepclassmembers class com.kaylakautai.inkle.model.Item { <fields>; }
-keepclassmembers class com.kaylakautai.inkle.model.VolumeInfo { <fields>; }
-keepclassmembers class com.kaylakautai.inkle.model.ImageLinks { <fields>; }

# Navigation 3 saves the back stack as route classes so it can be restored after the process is
# killed. Keep the route class names, in case that restore looks them up by name. (A precaution:
# it hasn't been confirmed against a release build; see the note on item 20 in IMPROVEMENTS.md.)
-keepnames class * implements androidx.navigation3.runtime.NavKey

# Firestore needs no rules: every document is written from a Map and read field by field
# (see model/StoredBook.kt), so nothing reflects on our classes.
