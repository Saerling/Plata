-keepattributes *Annotation*,InnerClasses,EnclosingMethod
# Servicios y receptores declarados en el manifiesto los mantiene R8 por sí solo.
-assumenosideeffects class android.util.Log { public static int d(...); public static int v(...); }
