# ProGuard / R8 rules for RupeeOrbit

# Preserve line numbers and anonymized source file names for Play Console stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Fix R8 Full Mode stripping no-arg constructors from ML Kit / Firebase ComponentRegistrars.
# (firebase-components:16.1.0 only keeps the class name without <init>(), causing MlKitContext.get() to return null.)
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
    public java.util.List getComponents();
}

# Preserve ML Kit on-device Text Recognition (bundled OCR pipeline, JNI bindings & dynamic lookup classes)
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.libraries.vision.visionkit.pipeline.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_bundled_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class com.google.android.gms.dynamite.descriptors.** { *; }

# Preserve Google Play Billing & Block Store classes under R8 Full Mode
-keep class com.android.billingclient.api.** { *; }
-keep class com.google.android.gms.auth.blockstore.** { *; }

# Preserve enum constants serialized to SQLite, JSON backups, and CSV files
-keepclassmembers enum com.rupeeorbit.app.model.** { *; }
-keepclassmembers enum com.rupeeorbit.app.ui.theme.OrbitThemeStyle { *; }
