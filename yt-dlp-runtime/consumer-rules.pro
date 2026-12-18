# Regras R8/ProGuard do modulo yt-dlp-runtime, aplicadas automaticamente
# a qualquer app que dependa dele (consumerProguardFiles).
#
# O ytdlp_runner.py (Python/Chaquopy) chama os callbacks Java POR NOME:
# log_callback.onLog(...), progress_callback.onProgressUpdate(...) e
# progress_callback.isCancelled(). Se o R8 renomear essas interfaces ou
# metodos no build de release, o Python nao encontra o atributo e todo
# download falha com:
#   AttributeError: 'z4' object has no attribute 'onLog'
# (bug real da 1.4.48: o keep existia so para com.gaplin.music.**, e estas
# interfaces vivem em dev.ffmpegkit_maintained.ytdlp.)
# NAO remover nem estreitar sem testar um download num APK/AAB de release
# minificado instalado no aparelho.
-keep class dev.ffmpegkit_maintained.ytdlp.** { *; }
-keep interface dev.ffmpegkit_maintained.ytdlp.** { *; }
-keepclassmembers class * implements dev.ffmpegkit_maintained.ytdlp.LogCallback {
    public void onLog(java.lang.String, java.lang.String);
}
-keepclassmembers class * implements dev.ffmpegkit_maintained.ytdlp.DownloadProgressCallback {
    public void onProgressUpdate(float, long, java.lang.String);
    public boolean isCancelled();
}
