# TWA / Android Browser Helper usa metadados, serviços e callbacks em runtime.
-keep class com.google.androidbrowserhelper.** { *; }
-dontwarn com.google.androidbrowserhelper.**

# Handler do Google Play Billing usado pelo TWA.
-keep class com.google.androidbrowserhelper.playbilling.** { *; }
-dontwarn com.google.androidbrowserhelper.playbilling.**
