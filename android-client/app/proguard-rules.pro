# Gson читает DTO через reflection; сохраняются только имена транспортных моделей.
-keep class ru.mirea.examcenter.android.model.** { *; }
-keepattributes Signature
-keepattributes *Annotation*
-dontwarn javax.annotation.**
