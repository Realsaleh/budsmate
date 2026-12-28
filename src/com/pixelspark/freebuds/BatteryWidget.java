package com.pixelspark.freebuds;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

/** Home-screen widget showing the last known battery levels. */
public class BatteryWidget extends AppWidgetProvider {
    public static final String PREFS = "battery_state";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) manager.updateAppWidget(id, buildViews(context));
    }

    public static void refresh(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            int[] ids = manager.getAppWidgetIds(
                    new ComponentName(context, BatteryWidget.class));
            for (int id : ids) manager.updateAppWidget(id, buildViews(context));
        } catch (Exception ignored) {}
    }

    private static RemoteViews buildViews(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_battery);
        v.setTextViewText(R.id.widget_title,
                p.getString("model", context.getString(R.string.app_name)));
        v.setTextViewText(R.id.widget_left,
                context.getString(R.string.widget_left) + "  " + pct(p.getInt("left", -1)));
        v.setTextViewText(R.id.widget_right,
                context.getString(R.string.widget_right) + "  " + pct(p.getInt("right", -1)));
        v.setTextViewText(R.id.widget_case,
                context.getString(R.string.widget_case) + "  " + pct(p.getInt("case", -1)));
        Intent open = new Intent(context, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (android.os.Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        v.setOnClickPendingIntent(R.id.widget_root,
                PendingIntent.getActivity(context, 0, open, flags));
        return v;
    }

    private static String pct(int v) { return v < 0 || v > 100 ? "—" : v + "%"; }
}
