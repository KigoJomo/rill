package ke.kigo.rill;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
/** Android's optional long-press Reconfigure screen. Changes affect this widget only. */
public final class WidgetConfigure extends Activity {
    @Override public void onCreate(Bundle state) {
        setTheme(Palette.of(this).dark()?R.style.AppTheme:R.style.AppThemeLight);
        super.onCreate(state);setResult(RESULT_CANCELED);
        int id=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);
        var manager=AppWidgetManager.getInstance(this);var info=manager.getAppWidgetInfo(id);
        if(id<0 || info==null || !info.provider.getPackageName().equals(getPackageName())) {finish();return;}
        Palette palette=Palette.of(this);float d=getResources().getDisplayMetrics().density;
        LinearLayout body=new LinearLayout(this);body.setOrientation(1);body.setPadding((int)(24*d),(int)(48*d),(int)(24*d),(int)(24*d));body.setBackgroundColor(palette.bg());
        TextView title=new TextView(this);title.setText("Make it yours");title.setTextSize(28);title.setTextColor(palette.ink());body.addView(title);
        TextView help=new TextView(this);help.setText("Resize on your home screen. Small cards show the essentials; taller cards add context. These choices apply only to this widget.");help.setTextSize(16);help.setTextColor(palette.muted());help.setPadding(0,(int)(16*d),0,(int)(24*d));body.addView(help);
        var prefs=WidgetOptions.prefs(this);
        Switch neutral=new Switch(this);neutral.setText("Quiet colours");neutral.setTextColor(palette.ink());neutral.setMinHeight((int)(56*d));neutral.setChecked(prefs.getBoolean(id+".neutral",false));body.addView(neutral);
        TextView hint=new TextView(this);hint.setText("Neutral cards instead of blue, ocean and orange. Over-budget warnings stay red.");hint.setTextColor(palette.muted());body.addView(hint);
        Switch exact=new Switch(this);exact.setText("Full amounts on small cards");exact.setTextColor(palette.ink());exact.setMinHeight((int)(56*d));exact.setChecked(prefs.getBoolean(id+".exact",false));body.addView(exact);
        TextView amountHint=new TextView(this);amountHint.setText("Off: 2.6K. On: 2,590. Larger numbers may use smaller text. Wider cards always show full amounts.");amountHint.setTextColor(palette.muted());body.addView(amountHint);
        boolean metric=info.provider.getClassName().startsWith(MetricWidget.class.getName()+"$");
        if(!metric) {exact.setVisibility(android.view.View.GONE);amountHint.setVisibility(android.view.View.GONE);}
        Button save=new Button(this);save.setText("Save widget");body.addView(save);
        save.setOnClickListener(v->{prefs.edit().putBoolean(id+".neutral",neutral.isChecked()).putBoolean(id+".exact",exact.isChecked()).apply();
            android.appwidget.AppWidgetProvider provider=info.provider.getClassName().equals(QuickEntryWidget.class.getName())?new QuickEntryWidget():
                info.provider.getClassName().equals(RillWidget.class.getName())?new RillWidget():
                info.provider.getClassName().equals(MetricWidget.Today.class.getName())?new MetricWidget.Today():
                info.provider.getClassName().equals(MetricWidget.Pace.class.getName())?new MetricWidget.Pace():new MetricWidget.Savings();
            provider.onUpdate(this,manager,new int[]{id});setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));finish();});
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(body);setContentView(scroll);
    }
}
