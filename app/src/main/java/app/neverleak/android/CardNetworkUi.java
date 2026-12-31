package app.neverleak.android;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.*;
import android.text.style.ReplacementSpan;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.JSONArray;

/** One local vector badge renderer for picker, form and flowing account subtitles. No external assets. */
final class CardNetworkUi {
  static List<String> read(JSONArray values){
    ArrayList<String> raw=new ArrayList<>(2);if(values!=null)for(int i=0;i<values.length();i++)raw.add(values.optString(i));
    return CardNetworks.ordered(raw);
  }
  static final class Mark {
    final CardNetworks.Brand brand; final int w,h; final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    final Drawable glyph;
    Mark(Ui ui,CardNetworks.Brand b){
      brand=b;float scale=Math.max(1f,Math.min(1.6f,ui.getResources().getConfiguration().fontScale));
      h=ui.dp(15*scale); w=ui.dp((b.id.equals("diners")?38:33)*scale);
      AccountIcons.Item local=AccountIcons.get(b.id);
      boolean withSymbol=b.id.equals("unionpay")||b.id.equals("mastercard")||b.id.equals("jcb");
      glyph=local!=null && withSymbol ? ui.getDrawable(Icons.get(local.glyph())).mutate() : null;
      if(glyph!=null)glyph.setTint(0xfff7fafc);
    }
    void draw(Canvas c,float x,float top){
      int save=c.save();c.translate(x,top);float radius=h*.20f;
      p.setStyle(Paint.Style.FILL);p.setColor(brand.bg);c.drawRoundRect(0,0,w,h,radius,radius,p);
      p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1f,h*.045f));p.setColor(0x66ffffff);
      float e=p.getStrokeWidth()*.5f;c.drawRoundRect(e,e,w-e,h-e,radius,radius,p);p.setStyle(Paint.Style.FILL);
      float tx=w*.5f,usable=w-h*.32f;
      if(glyph!=null){
        int g=Math.round(h*.81f),l=Math.round(h*.16f),t=(h-g)/2;
        glyph.setBounds(l,t,l+g,t+g);glyph.draw(c);tx=(l+g+w)*.5f;usable=w-l-g-h*.16f;
      }else if(brand.id.equals("maestro")){
        float rr=h*.19f,cy=h*.50f,left=h*.15f+rr;p.setColor(0xffe97576);c.drawCircle(left,cy,rr,p);
        p.setColor(0xff65bbec);c.drawCircle(left+rr*1.30f,cy,rr,p);float from=left+rr*2.3f;tx=(from+w)*.5f;usable=w-from-h*.15f;
      }else{
        p.setColor(brand.accent);c.drawRoundRect(w*.24f,h*.83f,w*.76f,h*.90f,h*.03f,h*.03f,p);
      }
      String mark=brand.mark();p.setColor(0xfff9fbff);p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextSize(h*.59f);
      if(p.measureText(mark)>usable)p.setTextSize(p.getTextSize()*usable/p.measureText(mark));
      p.setTextAlign(Paint.Align.CENTER);c.drawText(mark,tx,(h-p.ascent()-p.descent())*.5f-(glyph==null&&!brand.id.equals("maestro")?h*.035f:0),p);
      c.restoreToCount(save);
    }
  }
  static final class Token extends ReplacementSpan {
    final Mark mark;Token(Ui a,CardNetworks.Brand b){mark=new Mark(a,b);}
    @Override public int getSize(Paint p,CharSequence s,int start,int end,Paint.FontMetricsInt fm){
      if(fm!=null){int cy=(p.getFontMetricsInt().ascent+p.getFontMetricsInt().descent)/2;
        fm.ascent=Math.min(fm.ascent,cy-(mark.h+1)/2);fm.descent=Math.max(fm.descent,cy+(mark.h+1)/2);
        fm.top=Math.min(fm.top,fm.ascent);fm.bottom=Math.max(fm.bottom,fm.descent);}
      return mark.w;
    }
    @Override public void draw(Canvas c,CharSequence s,int start,int end,float x,int top,int y,int bottom,Paint p){
      mark.draw(c,x,y+(p.ascent()+p.descent()-mark.h)*.5f);
    }
  }
  static TextView caption(Ui a,String prefix,List<String> ids,String suffix,int color){
    TextView v=a.txt("",12,color,false);v.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
    v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
    if (android.os.Build.VERSION.SDK_INT >= 29)
      v.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
    v.setMaxLines(3);v.setEllipsize(TextUtils.TruncateAt.END);
    SpannableStringBuilder s=new SpannableStringBuilder(prefix);
    for(String id:ids){CardNetworks.Brand b=CardNetworks.get(id);if(b==null)continue;
      if(s.length()>0)s.append(' ');int pos=s.length();s.append('\uFFFC');s.setSpan(new Token(a,b),pos,pos+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}
    s.append(suffix);v.setText(s);
    String names=CardNetworks.names(ids);v.setContentDescription(prefix+(names.isEmpty()?"":(prefix.isEmpty()?"":", ")+names)+suffix);
    return v;
  }
  static View sample(Ui a,CardNetworks.Brand b){
    Mark mark=new Mark(a,b);
    View v=new View(a){@Override protected void onDraw(Canvas c){mark.draw(c,(getWidth()-mark.w)*.5f,(getHeight()-mark.h)*.5f);}};
    v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;
  }
  static void pick(Forms a,List<String> current,Consumer<List<String>> commit){
    CardNetworks.Selection pending=new CardNetworks.Selection(current);
    LinearLayout body=a.col(),grid=a.col(),footer=a.col(),actions=a.row();
    a.hint(body,Lang.either("选择卡面上实际标注的组织，双标卡最多选两个。","Choose the network printed on your card, or two for a co-badged card."));
    a.space(body,8);a.full(body,grid);
    a.hint(body,Lang.either("卡组织可不选。首次保存前会自动备份。若要同步含卡组织的账本，所有设备都需使用 Build 50 r3 或更新版本。","Card networks are optional. A local snapshot is saved before you first add one. To sync a ledger with card networks, all devices need Build 50 r3 or later."));
    TextView count=a.txt("",13,Ui.SUB,false);a.pad(count,3,5);a.full(footer,count);
    Runnable draw=new Runnable(){public void run(){
      grid.removeAllViews();
      a.columns(grid,2,CardNetworks.ALL.size(),idx->{
        CardNetworks.Brand b=CardNetworks.ALL.get(idx);boolean on=pending.contains(b.id);
        LinearLayout cell=a.col();cell.setGravity(Gravity.CENTER);
        cell.setBackground(a.box(on?Ui.SELECTED:Ui.FIELD,14,on?Ui.SKY:Ui.EDGE));
        a.add(cell,sample(a,b),60,23);
        TextView label=a.one(b.title(),13,on?Ui.TEXT:Ui.SUB,on);label.setGravity(Gravity.CENTER);label.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        a.add(cell,label,Ui.W,24);cell.setSelected(on);cell.setContentDescription(b.title());
        return a.act(cell,()->{if(!pending.toggle(b.id)){a.note(Lang.either("最多两个卡组织，请先取消一个。","Choose up to two. Deselect one first."));return;}run();});
      },56);
      count.setText(Lang.either("已选 ","Selected: ")+pending.size()+" / 2");
    }};
    draw.run();a.grow(actions,a.button(Lang.either("清除选择","Clear"),false,()->{pending.clear();draw.run();}),46);a.space(actions,8);
    a.grow(actions,a.button(Lang.t("完成"),true,()->{a.closePicker();commit.accept(pending.snapshot());}),46);
    a.full(footer,actions);
    a.showPanel(Lang.either("选择卡组织","Choose card networks"),body,null,null,null,true,footer);
  }
  private CardNetworkUi(){}
}
