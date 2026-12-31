package app.neverleak.android;

import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;

import static app.neverleak.android.Ui.*;

/** Native view-display preference only; never enters the ledger, its backup, or sync. */
final class Theme53 {
    static final String KEY="uiThemeMode53";
    static final String[] MODES={Theme53Palette.SYSTEM,Theme53Palette.SEA,Theme53Palette.MIST};
    private static Theme53Palette palette=Theme53Palette.DARK;
    static int heroFill(){return light()?0xeff5faff:0xd0182949;}
    static int heroStroke(){return light()?0x665075a1:0x66bdd9ff;}
    static boolean light(){return palette==Theme53Palette.LIGHT;}
    static boolean systemDark(Configuration c){return (c.uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;}
    static String mode(Ui a){return Theme53Palette.normalized(Vault.prefs(a).getString(KEY,Theme53Palette.SEA));}
    static String title(String mode){switch(Theme53Palette.normalized(mode)){
        case Theme53Palette.SYSTEM:return Lang.either("\u8ddf\u968f\u7cfb\u7edf","Follow system");
        case Theme53Palette.MIST:return Lang.either("\u6668\u96fe\u767d","Morning Mist White");
        default:return Lang.either("\u6df1\u6d77\u84dd","Deep Sea Blue");}}
    static boolean apply(Ui a, boolean systemNight){
        Theme53Palette p=Theme53Palette.resolve(mode(a),systemNight);
        boolean changed=palette!=p;palette=p;
        BG=p.bg;PANEL=p.panel;FIELD=p.field;EDGE=p.edge;TEXT=p.text;SUB=p.sub;DIM=p.dim;
        BLUE=p.blue;SKY=p.sky;MINT=p.mint;AMBER=p.amber;RED=p.red;PURPLE=p.purple;
        ACTION=p.action;BUTTON_PRIMARY=p.primary;SELECTED=p.selected;
        return changed;
    }
    static int selectedSubtitle(){return palette.selectedSubtitle();}
    static int style(){return light()?R.style.MorningMist53:R.style.Theme;}
    static double contrast(int fg,int bg){return Theme53Palette.contrast(fg,bg);}
    static int categoryInk(int rgb){return light()?Theme53Palette.inkOnMist(rgb):rgb;}
    static int inkColor(int rgb){
        if(!light()||rgb==Color.WHITE)return rgb;
        switch(rgb){
            case 0xffd3daf3:case 0xffdce5ff:case 0xffc4d6ff:case 0xffe7edff:return 0xff194974;
            case 0xffbec3d5:case 0xffc4d3df:return SUB;
            case 0xffa7d9ff:return SKY;
            default:return categoryInk(rgb);
        }
    }
    static int surfaceColor(int rgb){
        if(!light())return rgb;
        switch(rgb){
            case 0xff233955:return 0xffdcebf8; // wallet total
            case 0xff284257:return 0xffd7e8f6; // undo
            case 0xff482d39:return 0xffffe7eb; // destructive batch control
            case 0xffce4653:return RED;
            case 0xff526679:return 0xff879eae; // sheet grip
            case 0xff436680:return 0xff6494b4;
            case 0xff294358:return 0xff507488;
            case 0x26b2cbff:return 0xc4f5faff;
            case 0x50bdd9ff:return 0xff91adc5;
            default:return rgb;
        }
    }
    static void bars(Window w, boolean activityWindow){
        if(w==null)return;
        if(Build.VERSION.SDK_INT>=30){
            // Called before setContentView on cold launch: ensure the DecorView exists first.
            w.getDecorView();
            WindowInsetsController ctrl=w.getInsetsController();
            if(ctrl!=null){
                int flags=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctrl.setSystemBarsAppearance(light()?flags:0,flags);
            }
        }else{
            int flags=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            int old=w.getDecorView().getSystemUiVisibility();
            w.getDecorView().setSystemUiVisibility(light()?(old|flags):(old&~flags));
        }
        // The activity's inset-safe root owns pixels behind transparent system bars on API 30+.
        if(!activityWindow||Build.VERSION.SDK_INT<30){w.setStatusBarColor(BG);w.setNavigationBarColor(BG);}
    }
    static void refreshChrome(MainActivity a){
        if(a.root!=null)a.root.setBackgroundColor(BG);
        if(a.app!=null&&a.app.getChildAt(0)!=null)a.app.getChildAt(0).setBackgroundColor(BG);
        if(a.seam!=null)a.seam.setBackgroundColor(EDGE);
        if(a.batchBar!=null)a.batchBar.setBackground(a.box(PANEL,99,EDGE));
        if(a.dockShade!=null)a.dockShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{alpha(BG,0),alpha(BG,210),BG,BG}));
        if(a.dock!=null)a.dock.recolor53();
        // Never reload or reopen the book; render only its existing in-memory, already-authorized view.
        if(a.data!=null&&!a.locked&&a.scroll!=null&&a.reader!=null&&a.dock!=null){
            int y=a.scroll.getScrollY(),dy=a.reader.getScrollY();
            a.render(false);a.restorePosition(y,dy,null,0);
        }
    }
    static void choose(Ui a,Runnable after){
        LinearLayout options=a.col();String current=mode(a);
        for(String m:MODES){
            boolean active=m.equals(current);
            String sub=m.equals(Theme53Palette.SYSTEM)?Lang.either("\u968f\u8bbe\u5907\u7684\u6d45\u8272\u6216\u6df1\u8272\u8bbe\u7f6e\u5207\u6362","Matches the device\u2019s light or dark setting"):
                m.equals(Theme53Palette.SEA)?Lang.either("\u539f\u6709\u7684\u6df1\u84dd\u7070\u5916\u89c2","The original deep blue-gray appearance"):
                Lang.either("\u6e05\u4eae\u7684\u6d45\u8272\u5916\u89c2","A soft, light appearance");
            a.full(options,a.act(a.option("eye",SKY,title(m),sub,null,active),()->{
                a.closePicker();
                if(!active){
                    // This picker is exposed from preferences only; close the old-palette settings
                    // window, never arbitrary entry sheets in response to a system-mode change.
                    a.dismiss();
                    Vault.prefs(a).edit().putString(KEY,m).apply();
                    a.resolveTheme53(true);
                }
                if(after!=null)after.run();
            }));
        }
        a.showPanel(Lang.either("\u4e3b\u9898","Theme"),options,null,null,null,true);
    }
}
