// SPDX-License-Identifier: GPL-2.0-or-later
package com.retrolan.tv;

import android.content.Context;
import android.content.SharedPreferences;

final class LanguagePreference {
    private static final String FILE = "retrolan-ui", KEY = "language";
    private LanguagePreference() { }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(FILE, Context.MODE_PRIVATE); }
    static AppLanguage current(Context c) {
        return AppLanguage.choose(prefs(c).getString(KEY, null), c.getResources().getConfiguration().locale);
    }
    static AppLanguage manual(Context c) { return AppLanguage.explicit(prefs(c).getString(KEY, null)); }
    static void select(Context c, AppLanguage selected) {
        SharedPreferences.Editor edit = prefs(c).edit();
        if (selected == null) edit.remove(KEY);
        else edit.putString(KEY, selected.tag);
        edit.apply();
    }
}
