package app.neverleak.android;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Secondary panel: opening or cancelling this chooser never mutates the account form. */
final class InstitutionPicker {
  static void show(Forms a, String selected, int style, String accountName, Consumer<String> choose) {
    final List<String> recent=Arrays.asList(Vault.prefs(a).getString("institutionRecent","").split(","));
    final AccountIcons.Item suggested=AccountIcons.suggest(accountName);
    LinearLayout head=a.col(), filters=a.row();
    EditText query=a.edit(Lang.either("搜索地区、中文名、英文名或简称","Region, name or abbreviation"),"",80);
    a.full(head,query);a.space(head,6);
    HorizontalScrollView strip=new HorizontalScrollView(a);strip.setHorizontalScrollBarEnabled(false);strip.addView(filters);
    a.full(head,strip);a.space(head,4);
    ListView list=new ListView(a);list.setDivider(null);list.setItemsCanFocus(false);
    final class Rows extends BaseAdapter {
      // -1 is All, -2 is Recently used; other values are catalogue group indexes.
      int group=-1;
      final ArrayList<String> ids=new ArrayList<>();
      void refresh(){
        String q=query.getText().toString().trim();
        ids.clear();
        if(group==-1 && q.isEmpty()){
          ids.add("");
          AccountIcons.Item legacy=AccountIcons.get(selected);
          if(legacy!=null && legacy.group==5)ids.add(selected); // keep the old explicit circle; never infer a network.
        }
        if(group==-1 && q.isEmpty() && suggested!=null)ids.add(suggested.id);
        if(group==-2){
          for(String id:recent){AccountIcons.Item i=AccountIcons.get(id);if(i!=null&&i.group!=5&&i.matches(q))ids.add(id);}
        }else for(AccountIcons.Item i:AccountIcons.ALL){
          if(i.group!=5&&(group==-1||group==i.group)&&i.matches(q)&&!ids.contains(i.id))ids.add(i.id);
        }
        notifyDataSetChanged();list.setSelection(0);
      }
      void filters(){
        filters.removeAllViews();
        int[] groups={-1,-2,0,1,2,3,4,6};
        for(int g:groups){
          String display=g==-1?Lang.either("全部","All"):g==-2?Lang.either("最近","Recent"):AccountIcons.group(g);
          TextView chip=a.chip(display,group==g,()->{group=g;filters();refresh();});
          chip.setSelected(group==g); a.add(filters,chip,Ui.H,42);a.space(filters,4);
        }
      }
      public int getCount(){return Math.max(1,ids.size());}
      public String getItem(int n){return ids.isEmpty()?null:ids.get(n);}
      public long getItemId(int n){return n;}
      public boolean areAllItemsEnabled(){return false;}
      public boolean isEnabled(int n){return !ids.isEmpty();}
      public View getView(int pos,View recycled,ViewGroup parent){
        String id=getItem(pos);
        if(id==null){TextView empty=a.txt(Lang.either("暂无匹配图标，试试其他地区或关键词。","No matching icons. Try another region or keyword."),14,Ui.SUB,false);a.pad(empty,12,18);return empty;}
        AccountIcons.Item i=AccountIcons.get(id);
        if(i==null){
          AccountIcons.Item typeIcon=AccountIcons.defaultForStyle(style);
          return a.option(typeIcon.glyph(),typeIcon.color,Lang.either("跟随账户类型","Use account type icon"),Lang.either("随类型自动更新","Changes with the account type"),null,AccountIcons.get(selected)==null);
        }
        String sub=(Lang.en?i.zh:i.en)+" · "+AccountIcons.group(i.group);
        if(i.group==5)sub=Lang.either("圆形图标 · 卡组织在账户中单独设置","Round icon · Choose card networks in the account settings");
        if(i==suggested&&group==-1&&query.length()==0)sub=Lang.either("名称推荐 · ","Name match · ")+sub;
        return a.option(i.glyph(),i.color,i.title(),sub,null,id.equals(selected));
      }
    }
    Rows rows=new Rows(); rows.filters();rows.refresh();list.setAdapter(rows);
    list.setOnItemClickListener((host,v,pos,id)->{String val=rows.getItem(pos);if(val!=null){a.closePicker();choose.accept(val);}});
    query.setSingleLine(true);query.addTextChangedListener(new TextWatcher(){
      public void beforeTextChanged(CharSequence s,int start,int count,int after){}
      public void onTextChanged(CharSequence s,int start,int before,int count){}
      public void afterTextChanged(Editable e){rows.refresh();}
    });
    a.showPanel(Lang.either("全球账户图标","Account icon library"),list,head,null,null,true);
  }
  static void remember(Forms a,String id){
    if(AccountIcons.get(id)==null)return;
    LinkedHashSet<String> ids=new LinkedHashSet<>();ids.add(id);
    for(String prev:Vault.prefs(a).getString("institutionRecent","").split(","))if(ids.size()<8&&AccountIcons.get(prev)!=null)ids.add(prev);
    Vault.prefs(a).edit().putString("institutionRecent",String.join(",",ids)).apply();
  }
  private InstitutionPicker(){}
}
