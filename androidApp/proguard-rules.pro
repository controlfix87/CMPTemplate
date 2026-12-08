# Add project-specific ProGuard rules here.

# Release builds write no verbose or debug log lines.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
