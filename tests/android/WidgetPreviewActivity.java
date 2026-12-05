package ke.kigo.rill;
import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.os.Bundle;
import android.util.SizeF;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Disposable launcher host: real RemoteViews, real binding and measured host sizes. Never released. */
public final class WidgetPreviewActivity extends Activity {
    private static int nextHost=177;
    AppWidgetHost host;
    final List<AppWidgetHostView> previews = new ArrayList<>();
    @Override public void onCreate(Bundle state) {
        setTheme(Palette.of(this).dark() ? R.style.AppTheme : R.style.AppThemeLight);
        super.onCreate(state);
        host = new AppWidgetHost(this, nextHost++);
        host.startListening();
        Palette p = Palette.of(this);
        getWindow().getDecorView();
        getWindow().getInsetsController().setSystemBarsAppearance(p.dark() ? 0 : 8 | 16, 8 | 16);
        getWindow().setStatusBarColor(p.bg()); getWindow().setNavigationBarColor(p.bg());
        LinearLayout root = new LinearLayout(this); root.setOrientation(1); root.setPadding(dp(16),dp(8),dp(16),dp(8)); root.setBackgroundColor(p.bg());
        TextView heading = label("Rill widgets - " + (p.dark() ? "Dark" : "Light"), 22); root.addView(heading);
        boolean roomy=getIntent().getBooleanExtra("roomy",false);
        if(roomy) {
            row(root,"Today / Budget pace",MetricWidget.Today.class,new MetricWidget.Today(),156,156,156,156);
            // Bind a different provider in the right-hand position below via a dedicated row.
            row(root,"Savings - useful detail",MetricWidget.Savings.class,new MetricWidget.Savings(),156,156,156,156);
            row(root,"Overview - wider / expanded",RillWidget.class,new RillWidget(),156,156,188,188);
        } else {
        row(root, "Log cash", QuickEntryWidget.class, new QuickEntryWidget(), 56, 56, 156, 72);
        row(root, "Today", MetricWidget.Today.class, new MetricWidget.Today(), 56, 56, 156, 72);
        row(root, "Budget pace", MetricWidget.Pace.class, new MetricWidget.Pace(), 56, 56, 156, 72);
        row(root, "Set aside to invest", MetricWidget.Savings.class, new MetricWidget.Savings(), 56, 56, 156, 72);
        row(root, "Overview - compact / expanded", RillWidget.class, new RillWidget(), 156, 72, 156, 144);
        }
        root.setOnApplyWindowInsetsListener((view,insets)-> {
            var bars=insets.getInsets(android.view.WindowInsets.Type.systemBars());
            view.setPadding(dp(16)+bars.left,dp(8)+bars.top,dp(16)+bars.right,dp(8)+bars.bottom);
            return insets;
        });
        setContentView(root); root.requestApplyInsets();
    }
    private void row(LinearLayout root, String name, Class<?> type, AppWidgetProvider provider, int w, int h, int w2, int h2) {
        TextView title = label(name, 12); title.setPadding(0,dp(8),0,dp(3)); root.addView(title);
        LinearLayout line = new LinearLayout(this); line.setGravity(android.view.Gravity.CENTER_VERTICAL);
        AppWidgetHostView first = widget(type, provider, w, h); line.addView(first, new LinearLayout.LayoutParams(dp(w),dp(h)));
        AppWidgetHostView second = widget(getIntent().getBooleanExtra("roomy",false) && type==MetricWidget.Today.class ? MetricWidget.Pace.class : type, getIntent().getBooleanExtra("roomy",false) && type==MetricWidget.Today.class ? new MetricWidget.Pace() : provider, w2, h2); LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(w2),dp(h2)); params.leftMargin=dp(12); line.addView(second,params);
        root.addView(line);
    }
    private AppWidgetHostView widget(Class<?> type, AppWidgetProvider provider, int width, int height) {
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        int id = host.allocateAppWidgetId();
        ComponentName component = new ComponentName(this, type);
        Bundle options = new Bundle();
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,width); options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,width);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,height); options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,height);
        options.putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES,new ArrayList<>(List.of(new SizeF(width,height))));
        if (!manager.bindAppWidgetIdIfAllowed(id,component,options)) throw new AssertionError("Widget bind denied: " + type);
        var info = manager.getAppWidgetInfo(id);
        if (info == null) throw new AssertionError("No provider info");
        AppWidgetHostView view = host.createView(this,id,info); view.setPadding(0,0,0,0);
        if(getIntent().getBooleanExtra("roomy",false) && type==MetricWidget.Savings.class && previews.size()%2==1)
            WidgetOptions.prefs(this).edit().putBoolean(id+".neutral",true).putBoolean(id+".exact",true).commit();
        provider.onUpdate(this,manager,new int[]{id});
        previews.add(view);
        return view;
    }
    void resize(AppWidgetHostView view,int width,int height) {
        var params=view.getLayoutParams(); params.width=dp(width);params.height=dp(height);view.setLayoutParams(params);
        // This gallery removes normal launcher padding. Android's size API subtracts it, so
        // include that padding in its outer size to report the intended content dimensions.
        var padding=AppWidgetHostView.getDefaultPaddingForWidget(this,view.getAppWidgetInfo().provider,null);
        float density=getResources().getDisplayMetrics().density;
        view.updateAppWidgetSize(new Bundle(),List.of(new SizeF(width+(padding.left+padding.right)/density,
            height+(padding.top+padding.bottom)/density)));
    }
    private TextView label(String value,int sp) { TextView text=new TextView(this); text.setText(value); text.setTextColor(Palette.of(this).ink()); text.setTextSize(sp); text.setTypeface(Fonts.of(this,400)); return text; }
    int dp(int v) { return Math.round(v*getResources().getDisplayMetrics().density); }
    @Override public void onDestroy() { if(host!=null) { for(var v:previews) WidgetOptions.remove(this,new int[]{v.getAppWidgetId()});host.stopListening();host.deleteHost();} super.onDestroy(); }
}
