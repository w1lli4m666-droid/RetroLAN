// SPDX-License-Identifier: GPL-2.0-or-later
package com.retrolan.tv;

import java.util.Locale;

public final class AppLanguageTest {
    private static void expect(AppLanguage expected, AppLanguage actual, String condition){
        if(actual!=expected)throw new AssertionError(condition+": "+actual);
    }
    public static void main(String[] args){
        expect(AppLanguage.EN,AppLanguage.choose(null, new Locale("de","DE")),"unsupported fallback");
        expect(AppLanguage.EN,AppLanguage.choose(null, null),"no locale");
        expect(AppLanguage.EN,AppLanguage.choose("ES", Locale.FRANCE),"invalid manual fallback");
        expect(AppLanguage.JA,AppLanguage.choose(null, Locale.JAPAN),"system Japanese");
        expect(AppLanguage.KO,AppLanguage.choose(null, Locale.KOREA),"system Korean");
        expect(AppLanguage.ZH_CN,AppLanguage.choose(null, Locale.CHINA),"mainland simplified");
        expect(AppLanguage.ZH_CN,AppLanguage.choose(null, new Locale("zh","SG")),"Singapore simplified");
        for(String country:new String[]{"TW","HK","MO"}){
            expect(AppLanguage.ZH_TW,AppLanguage.choose(null, new Locale("zh",country)),"traditional region "+country);
        }
        expect(AppLanguage.ZH_TW,AppLanguage.choose(null,Locale.forLanguageTag("zh-Hant-CN")),"script overrides region");
        expect(AppLanguage.ZH_CN,AppLanguage.choose(null,Locale.forLanguageTag("zh-Hans-TW")),"explicit Hans overrides region");
        expect(AppLanguage.KO,AppLanguage.choose("ko",Locale.JAPAN),"manual overrides system");
        expect(AppLanguage.ZH_TW,AppLanguage.explicit("zh-tw"),"case-insensitive HTTP enum");
        expect(null,AppLanguage.explicit("fr"),"unrecognized HTTP enum");
        for(AppLanguage lang:AppLanguage.values()){
            for(AppLanguage.Text key:AppLanguage.Text.values()){
                String text=key==AppLanguage.Text.GAME_COUNT ? lang.t(key,7) : lang.t(key,"Wanderer's Run / 100%");
                if(text.trim().isEmpty())throw new AssertionError("Empty "+lang.tag+" "+key);
                if(key==AppLanguage.Text.DELETE_COVER_ASK || key==AppLanguage.Text.DELETE_GAME_ASK || key==AppLanguage.Text.ADD_HINT || key==AppLanguage.Text.UNTITLED){
                    if(!text.contains("Wanderer's Run / 100%"))throw new AssertionError("Missing interpolated name "+lang.tag);
                }
            }
        }
        System.out.println("PASS 5-locale routing, script/region precedence, unknown English fallback, overrides and formatting");
    }
}
