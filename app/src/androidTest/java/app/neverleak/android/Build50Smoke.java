package app.neverleak.android;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Run only on a disposable emulator, first against Build 49 (seed), then after an in-place upgrade. */
public final class Build50Smoke extends Instrumentation {
  MainActivity a; String suite,stage="start"; boolean disposable52, disposable53, disposable54;
  @Override public void onCreate(Bundle args){super.onCreate(args);suite=args.getString("suite","upgrade");disposable52="yes".equals(args.getString("disposable52"));disposable53="yes".equals(args.getString("disposable53"));disposable54="yes".equals(args.getString("disposable54"));start();}
  void check(boolean v){if(!v)throw new AssertionError(stage);}
  void ui(Runnable work) throws Exception {FutureTask<Void> f=new FutureTask<>(work,null);runOnMainSync(f);f.get(20,TimeUnit.SECONDS);}
  void await(String what, BooleanSupplier yes) throws Exception {stage=what; long end=SystemClock.elapsedRealtime()+30000;boolean[] ready={false};do{ui(()->ready[0]=yes.getAsBoolean());if(ready[0])return;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<end);throw new AssertionError("timeout: "+what);}
  View top(){Dialog d=a.picker!=null?a.picker:a.sheet;return d==null?a.root:d.getWindow().getDecorView();}
  View find(View v,String t){if(v instanceof TextView && t.contentEquals(((TextView)v).getText()))return v;if(t.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View hit=find(g.getChildAt(i),t);if(hit!=null)return hit;}}return null;}
  EditText hint(View v,String t){if(v instanceof EditText && t.contentEquals(((EditText)v).getHint()==null?"":((EditText)v).getHint()))return (EditText)v;
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){EditText e=hint(g.getChildAt(i),t);if(e!=null)return e;}}return null;}
  ListView list(View v){if(v instanceof ListView)return (ListView)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){ListView v0=list(g.getChildAt(i));if(v0!=null)return v0;}}return null;}
  void tap(String text) throws Exception {await(text,()->find(top(),text)!=null);ui(()->{View v=find(top(),text);while(v!=null&&!v.isClickable())v=v.getParent() instanceof View?(View)v.getParent():null;check(v!=null&&v.performClick());});}
  void shot(String id)throws Exception {SystemClock.sleep(600);Bitmap b=getUiAutomation().takeScreenshot();check(b!=null);try(FileOutputStream o=new FileOutputStream(new File(a.getExternalFilesDir(null),id+".png"))){check(b.compress(Bitmap.CompressFormat.PNG,100,o));}finally{b.recycle();}}
  JSONObject account(String id,String name,int style,String amount){return Core.obj("op","account","id",id,"name",name,"style",style,"day",a.day.toString(),"amount",amount);}
  void seed() throws Exception {
    stage="disposable empty ledger";ui(()->check(a.byId.isEmpty()));
    ui(()->a.save(account("b50cash","现金",2,"100.00"),"",null));await("seed cash",()->a.byId.containsKey("b50cash"));
    ui(()->a.save(account("b50book","旅行存折",3,"200.00"),"",null));await("seed passbook",()->a.byId.containsKey("b50book"));
    ui(()->a.save(Core.obj("op","row","id","b50lunch","a","b50cash","b","","day",a.day.toString(),"kind","out","cat","餐饮·早餐","amount","3.50","note","餐饮"),"",null));
    await("seed historical row",()->a.data.optLong("total")==29650);
    ui(()->a.save(Core.obj("op","category","kind","out","id","@b50custom","item",Core.obj("name","礼物","alias","","icon","star","color",0,"rank",0,"hidden",false)),"",null));
    await("seed custom category",()->a.library.item("out","@b50custom")!=null);
    ui(()->check(a.data.optLong("total")==29650));
  }
  void upgrade() throws Exception {
    stage="upgraded preview";ui(()->{
      check(a.byId.size()==2&&a.data.optLong("total")==29650);
      check(a.accountGlyph(a.byId.get("b50cash")).equals("inst_cash"));check(a.accountGlyph(a.byId.get("b50book")).equals("inst_passbook"));
      check(a.library.item("out","@b50custom")!=null);a.chooseLanguage(null);
    });
    tap("English");await("English UI",()->Lang.en);
    ui(()->{check(a.name("b50cash").equals("现金"));check(a.library.name("out","@b50custom").equals("礼物"));
      check(a.library.title("out","餐饮·早餐").contains("Breakfast"));
      check(a.data.optJSONArray("rows").optJSONObject(0).optString("cat").equals("餐饮·早餐"));
      a.account(a.byId.get("b50book"));});
    await("edit account",()->find(top(),"Institution icon")!=null);
    tap("Institution icon");
    await("live catalogue",()->list(top())!=null);
    ui(()->{EditText search=hint(top(),"Region, name or abbreviation");check(search!=null);search.setText("CMB");});
    await("search by abbreviation",()->find(top(),"China Merchants Bank")!=null);
    shot("b50-icon-search");
    ui(()->{ListView lv=list(top());int at=-1;for(int i=0;i<lv.getCount();i++)if("cmb".equals(lv.getItemAtPosition(i)))at=i;check(at>=0);
      lv.performItemClick(lv.getChildAt(0),at,lv.getAdapter().getItemId(at));});
    await("draft icon only",()->a.picker==null&&find(top(),"China Merchants Bank")!=null);
    ui(()->check(a.accountGlyph(a.byId.get("b50book")).equals("inst_passbook")));
    tap("Save changes");await("independent icon saved",()->a.sheet==null&&a.accountGlyph(a.byId.get("b50book")).equals("inst_cmb"));
    ui(()->{check(a.byId.get("b50book").optInt("style")==3&&a.data.optLong("total")==29650);
      a.account(a.byId.get("b50book"));});tap("Institution icon");ui(()->{ListView lv=list(top());lv.performItemClick(lv.getChildAt(0),0,lv.getAdapter().getItemId(0));});
    ui(()->a.dismiss());await("cancel keeps prior icon",()->a.accountGlyph(a.byId.get("b50book")).equals("inst_cmb"));
    ui(()->{a.go(3);});await("accounts page",()->a.page==3&&find(a.root,"My accounts")!=null);SystemClock.sleep(2800);shot("b50-accounts-en");
    ui(()->{a.quickEntry("out",true);});await("entry form",()->a.sheet!=null&&hint(top(),"Add a note")!=null);
    ui(()->{EditText memo=hint(top(),"Add a note");memo.setText("餐饮 · custom note");View amount=find(top(),"Amount");check(amount instanceof EditText);((EditText)amount).setText("12+8");});
    tap("Dining");await("category choice",()->find(top(),"Dining")!=null);
    ui(()->{check(find(top(),"中 / EN")==null);a.chooseLanguage(null);});tap("简体中文");await("Chinese editor",()->!Lang.en&&hint(top(),"添加备注")!=null);
    ui(()->{check(hint(top(),"添加备注").getText().toString().equals("餐饮 · custom note"));check(find(top(),"12+8")!=null);check(find(top(),"餐饮")!=null);});
    shot("b50-entry-zh");
    ui(()->a.chooseLanguage(null));tap("English");await("English editor again",()->Lang.en&&hint(top(),"Add a note")!=null);
    ui(()->{check(hint(top(),"Add a note").getText().toString().equals("餐饮 · custom note"));check(find(top(),"12+8")!=null);check(find(top(),"Dining")!=null);});
    shot("b50-entry-en");
    tap("Done");await("saved once",()->!a.saving&&a.sheet==null&&a.data.optLong("total")==27650);
    ui(()->a.tools.settings());await("language preference",()->find(top(),"Language / 语言")!=null);
    shot("b50-settings");tap("Language / 语言");tap("Follow system");
    ui(()->check(a.languageMode().equals("system")));
    await("persisted icon",()->LocalProfile.load(a).account("b50book").optString("institution").equals("cmb"));
  }
  void finalChecks() throws Exception {
    stage="final upgrade data";
    ui(()->{check(a.data.optLong("total")==27650 && a.byId.size()==2);
      check(a.accountGlyph(a.byId.get("b50book")).equals("inst_cmb"));a.chooseLanguage(null);});
    tap("English");
    ui(()->{a.go(1);});await("history in English",()->find(a.root,"Transactions")!=null&&a.data.optInt("rowCount")==2);
    ui(()->{a.query="Breakfast";a.literal=false;a.refresh(false);});
    await("English history match",()->a.data.optInt("matches")==1);
    ui(()->{check(a.data.optJSONArray("rows").optJSONObject(0).optString("id").equals("b50lunch"));a.literal=true;a.refresh(false);});
    await("literal mode does not translate user text",()->a.data.optInt("matches")==0);
    ui(()->{a.reset();a.go(3);a.app.setLayoutParams(new FrameLayout.LayoutParams(a.dp(320),a.dp(640)));});
    await("narrow layout",()->a.safeWidth==320&&!a.dual()&&find(a.root,"My accounts")!=null);
    ui(()->check(a.addEntry.getRight()<=a.scroll.getRight()));
    shot("b50-narrow");
    ui(()->{a.account(a.byId.get("b50book"));});
    ui(()->{EditText name=hint(top(),"e.g. ICBC · Passbook");check(name!=null);name.setText("草稿 · Account");a.chooseLanguage(null);});
    tap("简体中文");await("account form survives language change",()->find(top(),"草稿 · Account")!=null&&find(top(),"机构图标")!=null);
    ui(()->a.chooseLanguage(null));tap("English");await("English account form again",()->find(top(),"草稿 · Account")!=null);
    tap("Institution icon");await("narrow long bank name",()->find(top(),"Industrial and Commercial Bank of China")!=null);
    ui(()->{TextView title=(TextView)find(top(),"Industrial and Commercial Bank of China");
      check(title.getLayout()!=null&&title.getLayout().getEllipsisCount(title.getLineCount()-1)==0);a.dismiss();});
    ui(()->{a.app.setLayoutParams(new FrameLayout.LayoutParams(a.dp(720),a.dp(760)));});
    await("wide layout",()->a.dual()&&a.reader.getWidth()>0&&!a.app.isLayoutRequested());
    ui(()->{check(a.scroll.getRight()<=a.reader.getLeft());});
    // Real views at a synthetic fold/tablet width, not a claim of physical hinge coverage.
    SystemClock.sleep(900); // Capture the settled detail pane, not the first fold animation frame.
    Bitmap[] bmp={null};ui(()->{bmp[0]=Bitmap.createBitmap(a.app.getWidth(),a.app.getHeight(),Bitmap.Config.ARGB_8888);a.app.draw(new Canvas(bmp[0]));});
    try(FileOutputStream o=new FileOutputStream(new File(a.getExternalFilesDir(null),"b50-wide.png"))){bmp[0].compress(Bitmap.CompressFormat.PNG,100,o);}finally{bmp[0].recycle();}
    ui(()->{a.app.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));a.monthPicker();});
    await("localized month picker",()->find(top(),Lang.shortMonth(a.month))!=null);
    ui(()->a.dismiss());
    ui(()->{a.quickEntry("out",true);});
    await("localized date field",()->find(top(),Lang.displayDate(a.day))!=null);
    tap(Lang.displayDate(a.day));SystemClock.sleep(250);
    android.view.accessibility.AccessibilityNodeInfo win=getUiAutomation().getRootInActiveWindow();
    check(win!=null&&!win.findAccessibilityNodeInfosByText("Cancel").isEmpty()
      || win!=null&&!win.findAccessibilityNodeInfosByText("CANCEL").isEmpty());
    sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
    await("unchanged date after cancelling",()->find(top(),Lang.displayDate(a.day))!=null);
    ui(()->a.dismiss());
    ui(()->a.setArchive(a.byId.get("b50book"),true));await("archive",()->a.profile.archived("b50book")&&!a.saving);
    ui(()->{check(a.accountGlyph(a.byId.get("b50book")).equals("inst_cmb"));a.setArchive(a.byId.get("b50book"),false);});await("restore",()->!a.profile.archived("b50book")&&!a.saving);
    stage="encrypted portable backup round-trip";
    byte[] raw=Vault.open(Vault.read(Vault.file(a)));char[] pass="synthetic-build50-only".toCharArray();
    byte[] packed=Vault.portableFile(raw,pass.clone());byte[] restored=Vault.importFile(packed,pass.clone());check(Arrays.equals(raw,restored));Arrays.fill(pass,'\0');
    JSONObject preview=Core.ask(Core.obj("op","preview","replace",false,"choices",Core.obj(),"today",a.day.toString(),"displayLang","en"),restored);
    check(preview.optBoolean("identical"));
    ui(()->{a.tools.review(restored,false);});
    await("localized sync preview",()->find(top(),"Ledgers match")!=null);
    shot("b50-sync-en");
    tap("Done");
    ui(()->check(a.data.optLong("total")==27650));
  }

  ImageView labelBadge(View container,String label){
    View v=find(container,label);
    while(v!=null){
      if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;
        if(g.isClickable()&&g.getChildCount()>0&&g.getChildAt(0) instanceof ImageView)return (ImageView)g.getChildAt(0);}
      v=v.getParent() instanceof View?(View)v.getParent():null;
    }
    return null;
  }
  Bitmap badgePixels(ImageView v,int size){
    int px=a.dp(size);
    if(v.getWidth()!=px||v.getHeight()!=px){
      int spec=View.MeasureSpec.makeMeasureSpec(px,View.MeasureSpec.EXACTLY);
      v.measure(spec,spec);v.layout(0,0,px,px);
    }
    Bitmap out=Bitmap.createBitmap(px,px,Bitmap.Config.ARGB_8888);v.draw(new Canvas(out));return out;
  }
  void sameBadge(ImageView actual,AccountIcons.Item item,int size){
    check(actual!=null && item!=null && actual.getLayoutParams()!=null && actual.getLayoutParams().width==a.dp(size) && actual.getLayoutParams().height==a.dp(size));
    Bitmap actualPixels=badgePixels(actual,size), expected=badgePixels(a.tile(item.glyph(),item.color,size),size);
    try{check(actualPixels.sameAs(expected));}finally{actualPixels.recycle();expected.recycle();}
  }
  void iconRows(int style,boolean chooseCatalog)throws Exception{
    tap(Lang.either("机构图标","Institution icon"));
    await("icon rows",()->list(top())!=null&&list(top()).getAdapter()!=null);
    ui(()->{
      ListView lv=list(top());ListAdapter adapter=lv.getAdapter();
      AccountIcons.Item item=AccountIcons.defaultForStyle(style);int catalog=-1,follow=-1;
      for(int p=0;p<adapter.getCount();p++){
        Object id=adapter.getItem(p);if(item.id.equals(id))catalog=p; if("".equals(id))follow=p;
      }
      check(catalog>=0 && follow>=0);
      ViewGroup defaultRow=(ViewGroup)adapter.getView(follow,null,lv), explicitRow=(ViewGroup)adapter.getView(catalog,null,lv);
      sameBadge((ImageView)defaultRow.getChildAt(0),item,42);
      sameBadge((ImageView)explicitRow.getChildAt(0),item,42);
      int pos=chooseCatalog?catalog:follow;
      check(lv.performItemClick(chooseCatalog?explicitRow:defaultRow,pos,adapter.getItemId(pos)));
    });
    await("returned to the open account editor",()->a.picker==null&&a.sheet!=null);
  }
  void iconChecks()throws Exception{
    String prior=a.languageMode();int count=a.byId.size();long total=a.data.optLong("total");
    ui(()->{a.chooseLanguage(null);});tap("简体中文");
    ui(()->{a.account(null);});
    for(int k=0;k<8;k++){
      final int i=k,next=(i+1)%8;final AccountIcons.Item item=AccountIcons.defaultForStyle(i);
      tap(Ui.STYLES[i]);
      await("follow mode / "+i,()->find(top(),"跟随账户类型")!=null && labelBadge(top(),Ui.STYLES[i])!=null);
      ui(()->{sameBadge(labelBadge(top(),Ui.STYLES[i]),item,32);sameBadge(labelBadge(top(),"机构图标"),item,40);});
      if(i==0)shot("b50-icons-wechat");
      if(i==3)shot("b50-icons-passbook");
      iconRows(i,true);
      ui(()->{sameBadge(labelBadge(top(),"机构图标"),item,40);check(find(top(),"跟随账户类型")==null);});
      tap(Ui.STYLES[next]);
      ui(()->{sameBadge(labelBadge(top(),"机构图标"),item,40);}); // explicit binding survives a type change
      iconRows(next,false);
      ui(()->{sameBadge(labelBadge(top(),"机构图标"),AccountIcons.defaultForStyle(next),40);});
    }
    ui(()->{
      a.dismiss();
      LocalProfile saved=a.profile;
      try{
        for(int i=0;i<8;i++){
          String id="icon-memory-fixture-"+i;JSONObject dummy=Core.obj("id",id,"style",i);
          AccountIcons.Item base=AccountIcons.defaultForStyle(i);
          check(a.accountGlyph(dummy).equals(base.glyph())&&a.accountColor(dummy)==base.color);
          a.profile=saved.change(id,Core.obj("institution",base.id),false);
          check(a.accountGlyph(dummy).equals(base.glyph())&&a.accountColor(dummy)==base.color);
          a.profile=saved.change(id,Core.obj("institution","cmb","color",0xff6e7fa1),false);
          check(a.accountGlyph(dummy).equals("inst_cmb")&&a.accountColor(dummy)==0xff6e7fa1);
          a.profile=saved;
        }
      }finally{a.profile=saved;}
      check(a.byId.size()==count&&a.data.optLong("total")==total);
      a.chooseLanguage(null);
    });
    tap(prior.equals("system")?"跟随系统":prior.equals("en")?"English":"简体中文");
  }

  TextView withNetworks(View root,int count){
    if(root instanceof TextView){CharSequence t=((TextView)root).getText();
      if(t instanceof android.text.Spanned && ((android.text.Spanned)t).getSpans(0,t.length(),CardNetworkUi.Token.class).length==count)return (TextView)root;}
    if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){TextView v=withNetworks(g.getChildAt(i),count);if(v!=null)return v;}}
    return null;
  }
  void networkChecks()throws Exception{
    // Never mutate an occupied ledger: run this suite on its own empty disposable preview.
    ui(()->{check(a.byId.isEmpty()&&a.data.optInt("rowCount")==0);a.chooseLanguage(null);});tap("English");
    ui(()->a.account(null));await("initially hidden on WeChat",()->a.sheet!=null&&find(top(),"Card networks")==null);
    tap("Debit card");tap("Card networks");tap("Visa");tap("UnionPay");tap("JCB");
    ui(()->check(find(top(),"Selected: 2 / 2")!=null));tap("Done");
    await("two preview badges",()->withNetworks(top(),2)!=null);
    tap("Card networks");tap("Clear");ui(()->a.closePicker());await("cancel preserves both",()->withNetworks(top(),2)!=null);
    tap("Cash");await("temporarily hidden",()->find(top(),"Card networks")==null);
    tap("Credit card");await("draft restored before save",()->withNetworks(top(),2)!=null);
    ui(()->{EditText n=hint(top(),"e.g. CITIC card · 0628");check(n!=null);n.setText("Synthetic card");
      EditText amount=hint(top(),"0.00");check(amount!=null);amount.setText("12.34");});
    tap("Create account");await("persisted networks",()->a.byId.size()==1&&a.data.optLong("total")==1234&&a.sheet==null);
    final String id=a.byId.keySet().iterator().next();
    ui(()->{org.json.JSONObject c=a.byId.get(id);
      check(CardNetworkUi.read(c.optJSONArray("networks")).equals(Arrays.asList("unionpay","visa")));
      check(a.accountGlyph(c).equals("inst_credit"));a.go(3);});
    await("account subtitle contains two inline badges",()->a.page==3&&withNetworks(a.root,2)!=null);
    ui(()->{TextView row=withNetworks(a.root,2);check(row.getContentDescription().toString().contains("UnionPay")&&row.getContentDescription().toString().contains("Visa"));
      check(row.getText().toString().startsWith("Credit card"));a.app.setLayoutParams(new FrameLayout.LayoutParams(a.dp(320),a.dp(660)));});
    await("narrow card subtitle",()->a.safeWidth==320&&withNetworks(a.root,2)!=null&&withNetworks(a.root,2).getLayout()!=null);
    ui(()->{TextView row=withNetworks(a.root,2);check(row.getLayout().getEllipsisCount(row.getLineCount()-1)==0);});
    shot("b50-r3-card-networks");
    ui(()->{TextView row=withNetworks(a.root,2);row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);row.setTextDirection(View.TEXT_DIRECTION_RTL);});
    SystemClock.sleep(150);ui(()->{TextView row=withNetworks(a.root,2);check(row.getLayout().getEllipsisCount(row.getLineCount()-1)==0);});
    byte[] raw=Vault.open(Vault.read(Vault.file(a)));check(new org.json.JSONObject(new String(raw,java.nio.charset.StandardCharsets.UTF_8)).getInt("version")==3);
    check(!Vault.snapshots(a,"v2-before-networks-").isEmpty());
    byte[] old=Vault.open(Vault.read(Vault.snapshots(a,"v2-before-networks-").get(0)));
    check(new org.json.JSONObject(new String(old,java.nio.charset.StandardCharsets.UTF_8)).getInt("version")==2);
    byte[] restored=Vault.importFile(Vault.portableFile(raw,"network-fixture-pass".toCharArray()),"network-fixture-pass".toCharArray());check(Arrays.equals(raw,restored));
    ui(()->a.account(a.byId.get(id)));tap("Card networks");tap("Clear");tap("Done");tap("Save changes");
    await("clear saved",()->a.sheet==null&&CardNetworkUi.read(a.byId.get(id).optJSONArray("networks")).isEmpty()&&a.data.optLong("total")==1234);
    ui(()->a.account(a.byId.get(id)));tap("Card networks");tap("Maestro");tap("Done");tap("Passbook");tap("Save changes");
    await("non-card type stores no networks",()->a.sheet==null&&a.byId.get(id).optInt("style")==3&&CardNetworkUi.read(a.byId.get(id).optJSONArray("networks")).isEmpty()&&a.data.optLong("total")==1234);
  }

  @Override public void onStart(){Bundle result=new Bundle();int code=Activity.RESULT_CANCELED;try{
    if(!Build.FINGERPRINT.toLowerCase(Locale.ROOT).contains("generic")&&!Build.MODEL.toLowerCase(Locale.ROOT).contains("sdk"))throw new IllegalStateException("Disposable emulator required");
    if(suite.startsWith("plans52")&&(!disposable52||!getTargetContext().getPackageName().endsWith(".alpha")))throw new IllegalStateException("Explicit disposable emulator opt-in required");
    if(suite.endsWith("53")&&(!disposable53||!getTargetContext().getPackageName().equals("app.neverleak.android.alpha")))throw new IllegalStateException("Build53 isolated synthetic AVD opt-in required");
    if(suite.equals("ui54")&&(!disposable54||!getTargetContext().getPackageName().equals("app.neverleak.android.alpha")))throw new IllegalStateException("Build54 isolated synthetic AVD opt-in required");
    if(suite.startsWith("ccy56")&&(!disposable54||!getTargetContext().getPackageName().equals("app.neverleak.android.alpha")))throw new IllegalStateException("Currency UI: explicitly disposable preview required");
    if(suite.equals("entryPrefix56")&&(!disposable54||!getTargetContext().getPackageName().equals("app.neverleak.android.alpha")))throw new IllegalStateException("Entry prefix: explicitly disposable preview required");
    if(suite.equals("scroll57"))Build56DockCases.gate(this);
    if(suite.equals("dock56"))Build56DockCases.gate(this);
    if(suite.startsWith("type57")&&(!disposable54||!getTargetContext().getPackageName().equals("app.neverleak.android.alpha")))throw new IllegalStateException("Typography QA requires the disposable preview AVD");
    Intent i=new Intent(getTargetContext(),MainActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    long launchNanos54=SystemClock.elapsedRealtimeNanos();
    a=(MainActivity)startActivitySync(i);await("load ledger",()->a.loaded&&a.data!=null&&!a.saving);
    if(suite.equals("csv59Zh")){
      Build56DockCases.gate(this);
      ui(()->a.chooseLanguage(null));
      tap("简体中文");await("Chinese export",()->!Lang.en);
      Build53CsvCases.run(this);
    }else
    if(suite.equals("currency58"))Build58Cases.currency(this);else
    if(suite.equals("review58"))Build58Cases.run(this);else
    if(suite.equals("scroll57"))new Build57ScrollCases(this).run();else
    if(suite.equals("year57"))Build57YearCases.run(this);else
    if(suite.equals("entryPrefix56"))Build56EntryPrefixCases.run(this);else
    if(suite.equals("dock56"))Build56DockCases.run(this);else
    if(suite.startsWith("type57"))Build57TypographyCases.run(this);else
    if(suite.startsWith("ccy56"))Build56CurrencyCases.run(this);else
    if(suite.startsWith("epoch55"))Build55PlanEpochCases.run(this,suite);else if(suite.equals("upgrade54")||suite.equals("perf54Seed")||suite.equals("perf54Measure"))Build54PerfCases.go(this,suite,launchNanos54);else if(suite.equals("access54"))Build54AccessCases.go(this);else if(suite.equals("ui54"))Build54UiCases.run(this);else if(suite.equals("data54"))Build54DataCases.run(this);else if(suite.equals("csv53"))Build53CsvCases.run(this);else if(suite.equals("stats53"))Build53StatsCases.run(this);else if(suite.equals("theme53"))Build53ThemeCases.run(this);else if(suite.equals("home53")||suite.equals("homeWide53"))Build53HomeCases.run(this);else if((suite.equals("list53")||suite.equals("listWide53")))Build53ListReceiptCases.run(this);else if(suite.equals("plans52"))new Build52PlanCases(this).run();else if(suite.equals("plans52Compact"))new Build52PlanCases(this).layout(false);else if(suite.equals("plans52Wide"))new Build52PlanCases(this).layout(true);else if(suite.equals("fx51"))new Build51Cases(this).run();else if(suite.equals("networks"))networkChecks();else if(suite.equals("icons"))iconChecks();else if(suite.equals("seed49"))seed();else if(suite.equals("final"))finalChecks();else upgrade();
    result.putString("result","PASS "+suite);code=Activity.RESULT_OK;
  }catch(Throwable t){result.putString("result","FAIL "+stage+": "+t);android.util.Log.e("Build50Smoke",stage,t);}finally{finish(code,result);}}
}
