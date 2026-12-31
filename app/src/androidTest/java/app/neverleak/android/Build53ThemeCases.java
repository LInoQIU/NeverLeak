package app.neverleak.android;

import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsetsController;
import android.widget.EditText;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Isolated-AVD integration test. It never creates entries. Restore OS and local theme settings on exit. */
final class Build53ThemeCases {
    private static String cmd(Build50Smoke t,String command)throws Exception{
        try(InputStream s=new ParcelFileDescriptor.AutoCloseInputStream(t.getUiAutomation().executeShellCommand(command));
            ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[256];int n;while((n=s.read(b))!=-1)out.write(b,0,n);
            return new String(out.toByteArray(),StandardCharsets.UTF_8).trim();
        }
    }
    private static String osMode(Build50Smoke t)throws Exception{
        String mode=cmd(t,"cmd uimode night");
        for(String s:new String[]{"yes","no","auto"})if(mode.equalsIgnoreCase("Night mode: "+s))return s;
        throw new AssertionError("Unsupported disposable system night-mode response; no override applied");
    }
    private static final String THEME_LABEL_ZH="\u4e3b\u9898";
    static void select(Build50Smoke t,String mode)throws Exception{
        MainActivity a=t.a;
        t.ui(()->{a.dismiss();a.tools.settings();});
        t.tap(Lang.either(THEME_LABEL_ZH,"Theme"));
        t.tap(Theme53.title(mode));
        t.await("theme choice persisted",()->Theme53.mode(a).equals(mode));
        t.ui(a::dismiss);
    }
    static EditText edit(View v){
        if(v instanceof EditText&&((EditText)v).getInputType()%16==1)return (EditText)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){EditText e=edit(g.getChildAt(i));if(e!=null)return e;}}
        return null;
    }
    static void checkColors(Build50Smoke t,boolean light)throws Exception{
        MainActivity a=t.a;Theme53Palette p=light?Theme53Palette.LIGHT:Theme53Palette.DARK;
        t.await("resolved palette and visible root",()->Theme53.light()==light&&Ui.BG==p.bg&&Ui.PANEL==p.panel
            &&a.hasWindowFocus()&&a.sheet==null&&a.picker==null&&a.root.getBackground() instanceof ColorDrawable&&((ColorDrawable)a.root.getBackground()).getColor()==p.bg);
        t.ui(()->{
            t.check(a.txt("T",16,Ui.TEXT,false).getCurrentTextColor()==p.text);
            t.check(Theme53.contrast(p.text,p.panel)>=4.5 && Theme53.contrast(p.sub,p.field)>=4.5);
            t.check(Theme53.contrast(0xffffffff,p.primary)>=4.5);
            t.check(a.button("OK",true,()->{}).getCurrentTextColor()==0xffffffff);
            if(Build.VERSION.SDK_INT>=30) {
                int flags=a.getWindow().getInsetsController().getSystemBarsAppearance();
                t.check(((flags&WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS)!=0)==light);
            }
        });
    }
    static byte[] disk(MainActivity a)throws Exception{File f=Vault.file(a);return f.exists()?Vault.read(f):null;}
    static void run(Build50Smoke t)throws Exception{
        MainActivity a=t.a;
        if(!t.disposable53||!t.getTargetContext().getPackageName().endsWith(".alpha"))
            throw new IllegalStateException("Dedicated empty Build53 preview AVD only");
        t.ui(()->t.check(a.byId.isEmpty()&&a.data.optInt("rowCount")==0&&a.data.optInt("planCount")==0));
        String original=Theme53.mode(a), system=osMode(t); boolean had=Vault.prefs(a).contains(Theme53.KEY);
        byte[] before=disk(a);
        try{
            select(t,Theme53Palette.MIST);checkColors(t,true);t.shot("b53-home-mist");
            cmd(t,"cmd uimode night yes");
            t.await("Android switches night; explicit mist stays light",()->Theme53.systemDark(a.getResources().getConfiguration())&&Theme53.light());
            select(t,Theme53Palette.SYSTEM);checkColors(t,false);t.shot("b53-home-sea");
            final EditText[] draft={null};
            t.ui(()->{a.account(null);draft[0]=edit(t.top());t.check(draft[0]!=null);draft[0].setText("QA-53 unsaved theme draft");});
            cmd(t,"cmd uimode night no");
            t.await("open entry retains palette and draft after real Android configuration change",()->!Theme53.systemDark(a.getResources().getConfiguration())
                &&!Theme53.light()&&a.sheet!=null&&a.sheet.isShowing()&&draft[0].isAttachedToWindow()&&draft[0].getText().toString().equals("QA-53 unsaved theme draft"));
            t.ui(a::dismiss);checkColors(t,true);
            select(t,Theme53Palette.SEA);checkColors(t,false);
            t.check(Arrays.equals(before,disk(a)));t.ui(()->t.check(a.byId.isEmpty()&&a.data.optInt("rowCount")==0));
        }finally{
            cmd(t,"cmd uimode night "+system);
            t.ui(()->{a.dismiss();if(had)Vault.prefs(a).edit().putString(Theme53.KEY,original).apply();else Vault.prefs(a).edit().remove(Theme53.KEY).apply();a.resolveTheme53(true);});
        }
    }
}
