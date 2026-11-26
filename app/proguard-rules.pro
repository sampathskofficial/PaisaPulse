# Room entities and DAOs are kept by Room's generated code.
# Keep the notification listener service (referenced from the manifest).
-keep class com.paisapulse.notification.PaymentNotificationListener { *; }
# Strip verbose/debug logging in release builds.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
