# SpadeWise R8 Full Mode ProGuard rules
# Zero reflection is used by app, engine, tutor, explain, skins, or cards.
-dontwarn kotlin.annotations.**
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
