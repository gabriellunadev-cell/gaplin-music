# Regras R8/ProGuard do Gaplin Music (build de release, 1.4.43).
# O build de release NAO e assinado neste repositorio: nao ha keystore nem
# signingConfig aqui. A assinatura acontece fora do repo (Play Console /
# maquina do desenvolvedor) quando o AAB for gerado para publicacao.

# --- Regras padrao do Android ---
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes Exceptions

# --- Kotlin ---
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**

# --- AndroidX / WorkManager ---
# O WorkManager instancia os Workers por reflexao.
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.ListenableWorker { *; }
-keep class androidx.work.** { *; }
-dontwarn androidx.work.**

# --- Media3 / ExoPlayer ---
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# --- Chaquopy / Python (yt-dlp-runtime) ---
# O codigo Python e carregado em runtime; nada do lado Java pode ser removido
# se for acessado por nome a partir do Python.
-keep class com.chaquo.python.** { *; }
-dontwarn com.chaquo.python.**
-keep class * extends com.chaquo.python.PyObject { *; }

# --- QuickJS (biblioteca nativa carregada por JNI) ---
-keepclasseswithmembernames class * { native <methods>; }
-keep class com.gaplin.music.** { *; }

# --- Classes do app acessadas por reflexao / servicos do Manifest ---
-keep public class com.gaplin.music.playback.PlaybackService { *; }
-keep public class * extends android.app.Service { *; }
-keep public class * extends androidx.media3.session.MediaSessionService { *; }

# --- Parcelable / Serializable (intents e estado) ---
-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# --- Recursos ---
# Nao remover recursos referenciados por nome em runtime.
-keepclassmembers class **.R$* { public static <fields>; }
