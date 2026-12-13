// SPDX-License-Identifier: GPL-3.0-or-later
package dev.waveguest.panel;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.LocaleManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;
import android.widget.Toast;

import java.util.Locale;

final class Languages {
    private static final String[] TAGS = {"", "ru", "en", "zh"};
    private static final String APP = "interface";
    private static final String PREFS = "languages";

    private Languages() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // Before Android 13 the system has no per-app language picker.
    static Context wrap(Context c) {
        if (Build.VERSION.SDK_INT >= 33) return c;
        String language = prefs(c).getString(APP, "");
        if (language.isEmpty()) return c;
        Configuration override = new Configuration();
        override.setLocale(Locale.forLanguageTag(language));
        return c.createConfigurationContext(override);
    }

    private static String app(Context c) {
        if (Build.VERSION.SDK_INT >= 33) {
            LocaleList list = c.getSystemService(LocaleManager.class).getApplicationLocales();
            return list.isEmpty() ? "" : list.get(0).getLanguage();
        }
        return prefs(c).getString(APP, "");
    }

    private static int index(String tag) {
        for (int i = 1; i < TAGS.length; i++) if (TAGS[i].equals(tag)) return i;
        return 0;
    }

    private static String[] labels(Context c, boolean guest) {
        return new String[]{c.getString(guest ? R.string.lang_original : R.string.lang_system),
                "Русский", "English", "简体中文"};
    }

    static String appLabel(Context c) {
        return labels(c, false)[index(app(c))];
    }

    static void chooseApp(Activity a) {
        int selected = index(app(a));
        new AlertDialog.Builder(a).setTitle(R.string.lang_app)
                .setSingleChoiceItems(labels(a, false), selected, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == selected) return;
                    if (Build.VERSION.SDK_INT >= 33) {
                        a.getSystemService(LocaleManager.class)
                                .setApplicationLocales(LocaleList.forLanguageTags(TAGS[which]));
                    } else {
                        prefs(a).edit().putString(APP, TAGS[which]).apply();
                        a.recreate();
                    }
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private static String key(Device device) { return "guest-" + device.name(); }

    // Initialize only for new installations. Updating WaveGuest never opts in an old root.
    static void newInstall(Context c, Device device) {
        if (!device.ios() || prefs(c).contains(key(device))) return;
        String language = wrap(c).getResources().getConfiguration().getLocales().get(0).getLanguage();
        prefs(c).edit().putString(key(device), "ru".equals(language) || "zh".equals(language) ? language : "").apply();
    }

    static String guest(Context c, Device device) {
        return prefs(c).getString(key(device), "");
    }

    static String guestLabel(Context c, Device device) {
        return labels(c, true)[index(guest(c, device))];
    }

    static void chooseGuest(Activity a, Device device, boolean setup, Runnable render) {
        int selected = index(guest(a, device));
        new AlertDialog.Builder(a).setTitle(a.getString(R.string.lang_guest, device.system))
                .setSingleChoiceItems(labels(a, true), selected, (dialog, which) -> {
                    dialog.dismiss();
                    if (Device.current(a) != device) return;
                    prefs(a).edit().putString(key(device), TAGS[which]).apply();
                    render.run();
                    if (!setup && selected != which)
                        Toast.makeText(a, R.string.lang_next_boot, Toast.LENGTH_LONG).show();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }
}
