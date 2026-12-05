package ke.kigo.rill;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;

/** Real Android widget host visual and click checks, on synthetic ledger data only. */
public final class WidgetScreenshots extends Instrumentation {
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            var c=getTargetContext();
            for(String mode:new String[]{"light","dark"}) {
                c.getSharedPreferences(SavingPlan.PREFS,0).edit().putString("appearance",mode).commit();
                WidgetPreviewActivity activity=(WidgetPreviewActivity)startActivitySync(new Intent(c,WidgetPreviewActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                SystemClock.sleep(2500);
                runOnMainSync(()-> {
                    for(var widget:activity.previews) {
                        if(widget.getChildCount()==0 || error(widget)) throw new AssertionError("Widget failed to inflate");
                        if (!fits(widget, widget)) throw new AssertionError("Widget text extends beyond its host");
                        var value=(TextView)widget.findViewById(R.id.metric_value);
                        if(value!=null && (value.getText().length()==0 || value.getHeight()==0)) throw new AssertionError("Missing metric");
                    }
                });
                Bitmap bitmap=getUiAutomation().takeScreenshot();
                if(bitmap==null) throw new AssertionError("No widget screenshot");
                try(var out=new FileOutputStream(new File(c.getFilesDir(),mode+"-widgets.png"))) { bitmap.compress(Bitmap.CompressFormat.PNG,100,out); }
                bitmap.recycle();
                if(mode.equals("dark")) {
                    // Real pending-intent tap: safe screen navigation, never an investment submit.
                    var monitor=addMonitor(MainActivity.class.getName(),null,false);
                    runOnMainSync(()->activity.previews.get(4).findViewById(R.id.metric_root).performClick());
                    Activity opened=waitForMonitorWithTimeout(monitor,5000); removeMonitor(monitor);
                    if(opened==null) throw new AssertionError("Budget widget did not open app");
                    var tab=MainActivity.class.getDeclaredField("tab"); tab.setAccessible(true);
                    if(tab.getInt(opened)!=1) throw new AssertionError("Budget widget opened wrong screen");
                    runOnMainSync(opened::finish);
                }
                runOnMainSync(activity::finish); SystemClock.sleep(400);
            }
            if(Ledger.open(c).entries().size()!=6) throw new AssertionError("Widget changed transaction count");
            result.putString("stream","Widget host checks and screenshots passed.\n"); finish(Activity.RESULT_OK,result);
        } catch(Throwable e) { result.putString("stream",android.util.Log.getStackTraceString(e)); finish(Activity.RESULT_CANCELED,result); }
    }
    private static boolean fits(View root, View v) {
        if(v.getVisibility()!=View.VISIBLE) return true;
        if(v instanceof TextView t && t.getText().length()>0) {
            int[] host=new int[2], pos=new int[2]; root.getLocationOnScreen(host);v.getLocationOnScreen(pos);
            if(pos[1]<host[1] || pos[1]+v.getHeight()>host[1]+root.getHeight()+1) return false;
        }
        if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++) if(!fits(root,g.getChildAt(i))) return false;
        return true;
    }
    private static boolean error(View v) {
        if(v instanceof TextView t && t.getText().toString().toLowerCase(java.util.Locale.ROOT).contains("problem loading")) return true;
        if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++) if(error(g.getChildAt(i))) return true;
        return false;
    }
}
