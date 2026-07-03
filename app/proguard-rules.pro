# Reglas de ProGuard/R8 para el build release.
# v1 no ofusca (isMinifyEnabled = false), así que esto queda casi vacío.
# Si en el futuro se activa la minificación, kotlinx.serialization necesita
# conservar sus clases generadas:
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }
