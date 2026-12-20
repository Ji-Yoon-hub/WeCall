package local.wecall;

final class Diagnostics {
    static boolean demoActive() { return Demo.active != null; }
    static void trace(String message) { android.util.Log.i("WeCallFlow",message); }
}
