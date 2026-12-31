package app.neverleak.android;

import android.graphics.Paint;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A real, measured child under the amount (not an EditText overlay or a font-dependent underline). */
final class EntryAmountRule extends View {
  static final String TAG="entry-amount-rule";
  static final int COLOR=0xff8499b2;
  private final Forms screen;
  private EntryAmountRule(Forms a){
    super(a);screen=a;setTag(TAG);setBackground(a.box(COLOR,2,0));
    setFocusable(false);setClickable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }
  @Override protected void onMeasure(int widthSpec,int heightSpec){
    final int mode=MeasureSpec.getMode(widthSpec), room=MeasureSpec.getSize(widthSpec);
    int width=mode==MeasureSpec.UNSPECIFIED?screen.dp(136):
      Math.min(Math.max(0,room-screen.dp(12)),Math.max(screen.dp(120),Math.min(screen.dp(148),Math.round(room*.43f))));
    setMeasuredDimension(resolveSize(width,widthSpec),resolveSize(screen.dp(2),heightSpec));
  }
  static final String UNIT_TAG="entry-currency-prefix", LINE_TAG="entry-amount-line";

  // Measure the code first. Keep the two views centered as one group. A long expression
  // can scroll inside its real EditText without losing the fixed currency or caret.
  static final class AmountLine extends LinearLayout {
    final TextView unit; final EditText amount; final int gap, caret;
    final float normalPx, minPx; final Paint probe=new Paint();
    AmountLine(Forms a,TextView prefix,EditText input) {
      super(a);unit=prefix;amount=input;gap=a.dp(Ui.S8);caret=a.dp(2);
      normalPx=amount.getTextSize();
      minPx=TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,18,getResources().getDisplayMetrics());
      setTag(LINE_TAG);setOrientation(HORIZONTAL);setLayoutDirection(LAYOUT_DIRECTION_LTR);
      setGravity(Gravity.CENTER);setBaselineAligned(false);setMinimumHeight(a.dp(50));
      unit.setTag(UNIT_TAG);unit.setSingleLine(true);
      amount.setId(generateViewId());unit.setLabelFor(amount.getId());amount.setFontFeatureSettings("tnum");
      amount.setTextDirection(TEXT_DIRECTION_LTR);amount.setMinWidth(0);amount.setMinHeight(a.dp(50));
      // Preserve a small caret gutter, separate from the actual spacing token.
      amount.setPadding(0,0,caret,0);
      addView(unit,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
      LayoutParams inputLp=new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);
      inputLp.leftMargin=gap;addView(amount,inputLp);
      setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
      setOnClickListener(v->{amount.requestFocus();amount.performClick();});
    }
    @Override protected void onMeasure(int w,int h) {
      float size=normalPx;
      if(MeasureSpec.getMode(w)!=MeasureSpec.UNSPECIFIED) {
        int prefix=(int)Math.ceil(unit.getPaint().measureText(unit.getText().toString()));
        int room=Math.max(1,MeasureSpec.getSize(w)-getPaddingLeft()-getPaddingRight()-prefix-gap-caret-2);
        CharSequence value=amount.length()==0?amount.getHint():amount.getText();
        probe.set(amount.getPaint());probe.setTextSize(normalPx);
        float need=value==null?0:probe.measureText(value,0,value.length());
        if(need>room)size=Math.max(minPx,normalPx*room/need);
      }
      if(Math.abs(amount.getTextSize()-size)>0.25f)amount.setTextSize(TypedValue.COMPLEX_UNIT_PX,size);
      super.onMeasure(w,h);
    }
  }

  static LinearLayout field(Forms a,EditText amount,TextView unit){
    LinearLayout column=a.col();column.setGravity(Gravity.CENTER_HORIZONTAL);
    column.addView(new AmountLine(a,unit,amount),new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
    column.addView(new EntryAmountRule(a),new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,a.dp(2)));
    return column;
  }
}
