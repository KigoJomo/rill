package ke.kigo.rill;
import android.content.Context;
import android.content.ContextWrapper;
/** Preferences belong to each launcher instance, never the ledger or app theme. */
final class WidgetOptions extends ContextWrapper {
    final int id;
    WidgetOptions(Context c,int id) { super(c); this.id=id; }
    static android.content.SharedPreferences prefs(Context c) { return c.getSharedPreferences("widgets",0); }
    static boolean muted(Context c) { return c instanceof WidgetOptions w && prefs(c).getBoolean(w.id+".neutral",false); }
    static boolean exact(Context c) { return c instanceof WidgetOptions w && prefs(c).getBoolean(w.id+".exact",false); }
    static WidgetArt.Surface surface(Context c,WidgetArt.Surface s) { return muted(c) && s!=WidgetArt.Surface.OVER ? WidgetArt.Surface.NEUTRAL:s; }
    static void remove(Context c,int[] ids) { var e=prefs(c).edit();for(int id:ids) {e.remove(id+".neutral");e.remove(id+".exact");}e.apply(); }
}
