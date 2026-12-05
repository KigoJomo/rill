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
    private String suffix="";
    @Override public void onCreate(Bundle args) { super.onCreate(args); suffix=args.getString("suffix", ""); start(); }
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
                try(var out=new FileOutputStream(new File(c.getFilesDir(),mode+"-widgets"+suffix+".png"))) { bitmap.compress(Bitmap.CompressFormat.PNG,100,out); }
                bitmap.recycle();
                // Minimum wide height must also work for quick-entry and the overview.
                for(int index:new int[]{1,8}) {
                    var shortWidget=activity.previews.get(index);
                    runOnMainSync(()->activity.resize(shortWidget,156,56)); SystemClock.sleep(500);
                    runOnMainSync(()-> { if(!fits(shortWidget,shortWidget)) throw new AssertionError("Minimum-height widget"); });
                }
                var dashboard=activity.previews.get(9);
                runOnMainSync(()->activity.resize(dashboard,156,128)); SystemClock.sleep(500);
                runOnMainSync(()-> { if(!fits(dashboard,dashboard)) throw new AssertionError("Minimum dashboard height"); });
                // Resize one bound widget in place, through the same host API a launcher uses.
                var resizing=activity.previews.get(2);
                runOnMainSync(()-> {
                    activity.resize(resizing,156,56);
                });
                SystemClock.sleep(800);
                runOnMainSync(()-> {
                    TextView value=resizing.findViewById(R.id.metric_value);
                    TextView heading=resizing.findViewById(R.id.metric_label);
                    if(value==null || heading==null || !heading.getText().toString().contains("KSh") || !fits(resizing,resizing)) throw new AssertionError("Resized wide layout");
                });
                runOnMainSync(()-> {
                    activity.resize(resizing,56,56);
                });
                SystemClock.sleep(800);
                runOnMainSync(()-> {
                    TextView value=resizing.findViewById(R.id.metric_value);
                    TextView heading=resizing.findViewById(R.id.metric_label);
                    if(value==null || heading==null || !heading.getText().toString().equals("Today")
                        || !resizing.findViewById(R.id.metric_root).getContentDescription().toString().contains("KSh") || !fits(resizing,resizing))
                        throw new AssertionError("Resized compact layout");
                });
                if(mode.equals("dark")) {
                    checkAction(activity,4,R.id.metric_root,1,false);
                    checkAction(activity,6,R.id.metric_root,3,false);
                    checkAction(activity,2,R.id.metric_root,0,true);
                    checkAction(activity,0,R.id.quick_entry,0,true);
                    checkAction(activity,9,R.id.widget_action,0,true);
                }
                runOnMainSync(activity::finish); SystemClock.sleep(400);
                WidgetPreviewActivity roomy=(WidgetPreviewActivity)startActivitySync(new Intent(c,WidgetPreviewActivity.class).putExtra("roomy",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                SystemClock.sleep(1500);
                runOnMainSync(()->{for(var widget:roomy.previews) if(error(widget)||!fits(widget,widget)) throw new AssertionError("Roomy widget layout");});
                Bitmap extra=getUiAutomation().takeScreenshot();
                try(var out=new FileOutputStream(new File(c.getFilesDir(),mode+"-widgets-roomy"+suffix+".png"))) {extra.compress(Bitmap.CompressFormat.PNG,100,out);}extra.recycle();
                // Independently configured instances must not change one another.
                runOnMainSync(()-> {
                    int colorful=roomy.previews.get(2).getAppWidgetId(),quiet=roomy.previews.get(3).getAppWidgetId();
                    if(WidgetOptions.muted(new WidgetOptions(c,colorful)) || !WidgetOptions.muted(new WidgetOptions(c,quiet))) throw new AssertionError("Widget instance preferences leaked: "+colorful+"="+WidgetOptions.muted(new WidgetOptions(c,colorful))+", "+quiet+"="+WidgetOptions.muted(new WidgetOptions(c,quiet)));
                });
                int configuredId=roomy.previews.get(2).getAppWidgetId();
                WidgetConfigure config=(WidgetConfigure)startActivitySync(new Intent(c,WidgetConfigure.class).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,configuredId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                SystemClock.sleep(400);
                runOnMainSync(()-> {
                    ViewGroup content=config.findViewById(android.R.id.content);
                    setOptions(content);
                    clickSave(content);
                });
                SystemClock.sleep(500);
                if(!WidgetOptions.muted(new WidgetOptions(c,configuredId)) || !WidgetOptions.exact(new WidgetOptions(c,configuredId))) throw new AssertionError("Configuration was not saved");
                runOnMainSync(()->{for(var widget:roomy.previews) if(error(widget)||!fits(widget,widget)) throw new AssertionError("Configured widget failed");});
                runOnMainSync(roomy::finish);SystemClock.sleep(400);
            }
            if(Ledger.open(c).entries().size()!=6) throw new AssertionError("Widget changed transaction count");
            result.putString("stream","Widget host checks and screenshots passed.\n"); finish(Activity.RESULT_OK,result);
        } catch(Throwable e) { result.putString("stream",android.util.Log.getStackTraceString(e)); finish(Activity.RESULT_CANCELED,result); }
    }
    private static void setOptions(View v) {
        if(v instanceof android.widget.Switch s) s.setChecked(true);
        if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++) setOptions(g.getChildAt(i));
    }
    private static void clickSave(View v) {
        if(v instanceof android.widget.Button b && b.getText().toString().equals("Save widget")) { b.performClick();return; }
        if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++) clickSave(g.getChildAt(i));
    }
    private void checkAction(WidgetPreviewActivity activity,int index,int target,int expectedTab,boolean form) throws Exception {
        var monitor=addMonitor(MainActivity.class.getName(),null,false);
        runOnMainSync(()->activity.previews.get(index).findViewById(target).performClick());
        Activity opened=waitForMonitorWithTimeout(monitor,5000); removeMonitor(monitor);
        if(opened==null) throw new AssertionError("Widget did not open app: " + index);
        var tab=MainActivity.class.getDeclaredField("tab"); tab.setAccessible(true);
        if(tab.getInt(opened)!=expectedTab) throw new AssertionError("Widget opened wrong screen: " + index);
        if(form) {
            var field=MainActivity.class.getDeclaredField("manualEntryDialog"); field.setAccessible(true);
            if(!(field.get(opened) instanceof android.app.Dialog dialog) || !dialog.isShowing()) throw new AssertionError("No cash form");
        }
        runOnMainSync(opened::finish); SystemClock.sleep(400);
    }
    private static boolean fits(View root, View v) {
        if(v.getVisibility()!=View.VISIBLE) return true;
        if(v instanceof TextView t && t.getText().length()>0) {
            int[] host=new int[2], pos=new int[2]; root.getLocationOnScreen(host);v.getLocationOnScreen(pos);
            if(pos[1]<host[1] || pos[1]+v.getHeight()>host[1]+root.getHeight()+1) return false;
            if(t.getLayout()!=null && t.getLayout().getHeight()>t.getHeight()-t.getCompoundPaddingTop()-t.getCompoundPaddingBottom()+1)
                throw new AssertionError("Clipped glyphs: " + t.getText());
            if((t.getId()==R.id.metric_value || t.getId()==R.id.quick_entry_title || t.getId()==R.id.widget_spent || t.getId()==R.id.widget_action) && t.getLayout()!=null && t.getLayout().getEllipsisCount(0)>0)
                throw new AssertionError("Truncated primary text: " + t.getText());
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
