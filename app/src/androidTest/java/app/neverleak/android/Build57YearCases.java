package app.neverleak.android;
import android.view.View;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;
import java.util.Arrays;
import static app.neverleak.android.Core.*;
/** Real year control, blocked read cancellation, recovery and no writes; synthetic AVD only. */
final class Build57YearCases {
  static void run(Build50Smoke t)throws Exception{
    if(!t.disposable54||!"app.neverleak.android.alpha".equals(t.getTargetContext().getPackageName()))
      throw new IllegalStateException("Explicit disposable preview required");
    MainActivity a=t.a;
    t.ui(()->{t.check(!a.hidden&&!a.locked&&!a.saving&&a.data.optInt("planCount")==0&&a.data.optInt("rowCount")==0);a.go(2);});
    String day=Lang.t("日均支出"), month=Stats53Ui.tr("月度","Month"), year=Stats53Ui.tr("年度","Year");
    t.await("real monthly report",()->a.page==2&&t.find(a.root,day)!=null);
    byte[] original=Vault.read(Vault.file(a));
    CountDownLatch release=new CountDownLatch(1),entered=new CountDownLatch(1);
    Future<?> hold=WORK.submit(()->{entered.countDown();try{if(!release.await(20,TimeUnit.SECONDS))throw new AssertionError("latch timeout");}catch(InterruptedException ex){throw new AssertionError(ex);}});
    try{
      t.check(entered.await(5,TimeUnit.SECONDS));
      t.tap(year);
      t.ui(()->{t.check(!a.stats53.annual&&t.find(a.root,day)!=null&&t.find(a.root,month).isSelected());});
      t.tap(month);
    }finally{release.countDown();}
    hold.get(5,TimeUnit.SECONDS);WORK.submit(()->{}).get(5,TimeUnit.SECONDS);
    t.ui(()->{t.check(!a.stats53.annual&&t.find(a.root,day)!=null&&t.find(a.root,year)!=null);});
    t.tap(year);t.await("correct annual report commits",()->a.stats53.annual&&t.find(a.root,a.month.getYear()+"-01-01 – "+a.month.getYear()+"-12-31")!=null);
    t.tap(month);t.await("monthly report returns",()->!a.stats53.annual&&t.find(a.root,day)!=null);
    t.check(Arrays.equals(original,Vault.read(Vault.file(a))));
  }
}
