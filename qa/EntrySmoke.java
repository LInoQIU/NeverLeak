package cn.xiaoyu.ledger;

import android.app.*;
import android.content.Intent;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.function.BooleanSupplier;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

// Instrument only the separate Build 34 preview, on an empty disposable emulator.
public final class EntrySmoke extends Instrumentation {
  MainActivity a;
  Forms.Editor editor;
  String stage;
  public void onCreate(Bundle args) { super.onCreate(args); start(); }
  void ui(Runnable r) throws Exception {
    FutureTask<Void> task = new FutureTask<>(r, null);
    runOnMainSync(task);
    task.get(30, TimeUnit.SECONDS);
  }
  void await(String label, BooleanSupplier condition) throws Exception {
    stage = label;
    android.util.Log.i("EntrySmoke", label);
    long until = SystemClock.uptimeMillis() + 60000;
    boolean[] yes = {false};
    while (!yes[0]) {
      SystemClock.sleep(200);
      ui(() -> yes[0] = condition.getAsBoolean());
      if (SystemClock.uptimeMillis() > until) throw new AssertionError(label);
    }
  }
  View find(View v, String text) {
    if (v instanceof TextView && text.contentEquals(((TextView)v).getText())) return v;
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup)v;
      for (int i = 0; i < g.getChildCount(); i++) {
        View hit = find(g.getChildAt(i), text);
        if (hit != null) return hit;
      }
    }
    return null;
  }
  EditText input(View v) {
    if (v instanceof EditText) return (EditText)v;
    if (v instanceof ViewGroup) {
      ViewGroup g=(ViewGroup)v;
      for (int i=0;i<g.getChildCount();i++) {
        EditText field=input(g.getChildAt(i));
        if (field!=null) return field;
      }
    }
    return null;
  }
  View top() {
    Dialog panel = a.picker != null ? a.picker : a.sheet;
    return panel == null ? a.root : panel.getWindow().getDecorView();
  }
  View button(String text) {
    View v = find(top(), text);
    while (v != null && !v.isClickable()) v = v.getParent() instanceof View ? (View)v.getParent() : null;
    return v;
  }
  void tap(String text) throws Exception {
    await(text, () -> button(text) != null);
    ui(() -> { if (!button(text).performClick()) throw new AssertionError(text); });
  }
  void check(boolean b) { if(!b) throw new AssertionError(stage); }
  void shot(String name) throws Exception {
    SystemClock.sleep(1100);
    android.graphics.Bitmap bitmap = getUiAutomation().takeScreenshot();
    if (bitmap == null) return;
    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
    bitmap.recycle();
    byte[] bytes = out.toByteArray();
    for (int i = 0; i < bytes.length; i += 16384) {
      Bundle part = new Bundle();
      part.putString("chunk", name + " " + android.util.Base64.encodeToString(
          bytes, i, Math.min(bytes.length-i, 16384), android.util.Base64.NO_WRAP));
      sendStatus(1, part);
    }
  }
  public void onStart() {
    Bundle result = new Bundle();
    try {
      check(getTargetContext().getPackageName().equals("cn.xiaoyu.ledger.preview34"));
      a = (MainActivity)startActivitySync(new Intent(getTargetContext(), MainActivity.class)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      await("loaded", () -> a.data != null && a.loaded && !a.saving);
      ui(() -> check(a.accounts.length() == 0 && a.data.optInt("rowCount")==0));
      for (int i=0; i<2; i++) {
        int n=i;
        ui(() -> a.save(Core.obj("op","account","id","test"+n,"name",n==0?"日常钱包":"储蓄卡",
            "amount",n==0?"3600":"2000","day",a.day.toString(),"style",n), "", null));
        await("account "+i, () -> !a.saving && a.accounts.length()==n+1);
      }
      ui(() -> { a.reduce=true; editor=a.new Editor(null,"test0",false);editor.show(); });
      await("fresh", () -> find(top(),"未选择")!=null && editor.cat.isEmpty());
      ui(() -> {
        check(button("细分分类")==null);
        editor.amount.setText("36.50");
        editor.noteField.setText("周末午餐");
      });
      shot("entry");
      tap("餐饮");
      await("meal", () -> find(top(),"早餐")!=null);
      shot("meal");
      tap("午餐");
      ui(() -> check(editor.cat.equals("餐饮·午餐") && button("午餐")==null));
      tap("居家");
      await("house", () -> find(top(),"买房")!=null);
      shot("house");
      ui(() -> a.closePicker());
      ui(() -> check(editor.cat.equals("餐饮·午餐")));
      tap("收入");
      ui(() -> check(editor.cat.isEmpty()));
      tap("转账");
      ui(() -> check(editor.cat.equals("转账") && !editor.from.equals(editor.to)));
      tap("支出");
      ui(() -> check(editor.cat.equals("餐饮·午餐") && editor.noteField.getText().toString().equals("周末午餐")));
      shot("chosen");
      tap("保存这笔账");
      await("save", () -> !a.saving && a.data.optInt("rowCount")==1);
      ui(() -> a.list("", "", "", false));
      await("history", () -> find(top(),"1 笔流水")!=null);
      ui(() -> { if (a.toast != null) a.toast.cancel(); a.monthPicker(); });
      shot("period");
      tap("全部日期");
      await("all dates", () -> a.all && find(top(),"全部日期")!=null);
      ui(() -> { a.query="吃饭"; a.refresh(false); });
      await("related", () -> a.data.optInt("related")==1);
      shot("history");
      tap("仅看原文");
      await("literal", () -> a.literal && a.data.optInt("matches")==0);
      tap("开启关联");
      await("reset", () -> a.data.optInt("matches")==1);
      tap("类型与分类");
      tap("居家");
      await("search", () -> a.picker!=null && input(top())!=null);
      ui(() -> input(top()).setText("maifnag"));
      await("fuzzy", () -> find(top(),"买房")!=null);
      shot("search");
      tap("买房");
      await("filter", () -> a.category.equals("居家·买房") && a.data.optInt("matches")==0);
      ui(() -> { editor=a.new Editor(null,"test0",false);editor.show();check(editor.cat.isEmpty()); });
      tap("保存这笔账");
      await("required", () -> a.picker!=null && !a.saving && a.data.optInt("rowCount")==1);
      result.putString("result","PASS");
      finish(Activity.RESULT_OK,result);
    } catch(Throwable t) {
      android.util.Log.e("EntrySmoke","Stage "+stage,t);
      result.putString("failure",stage+" "+t);
      finish(Activity.RESULT_CANCELED,result);
    }
  }
}
