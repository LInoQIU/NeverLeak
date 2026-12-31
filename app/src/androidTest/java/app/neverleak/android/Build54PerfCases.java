package app.neverleak.android;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.*;
/** Disposable .alpha AVD only. The performance fixture is synthetic. No personal device data. */
final class Build54PerfCases {
  static final int COUNT=10000;
  static void go(Build50Smoke t, String which, long launchNanos) throws Exception {
    if(!t.disposable54||!"app.neverleak.android.alpha".equals(t.getTargetContext().getPackageName())||
       !(Build.MODEL.toLowerCase(Locale.ROOT).contains("sdk")||Build.FINGERPRINT.toLowerCase(Locale.ROOT).contains("generic")))throw new IllegalStateException("disposable54 blank emulator required");
    final MainActivity a=t.a; final long readyMs=(SystemClock.elapsedRealtimeNanos()-launchNanos)/1_000_000L;
    if("upgrade54".equals(which)){
      t.ui(()->t.check(a.byId.size()==1&&a.byId.values().stream().allMatch(x->"QA-52 CNY".equals(x.optString("name")))&&a.data.optInt("planCount")==2&&a.data.optInt("rowCount")==3&&a.data.optLong("exp")==10425));
      t.check(Core.ask(Core.obj("op","formatTransition"),Core.EMPTY).optInt("live")==5);return;
    }
    if("perf54Seed".equals(which)){
      t.ui(()->t.check(a.byId.isEmpty()&&a.data.optInt("rowCount")==0&&!a.hidden&&!a.locked));String day=a.day.toString();JSONArray rows=new JSONArray();
      for(int i=0;i<COUNT;i++)rows.put(Core.obj("id","p54row"+i,"a","qa54cash","b","","kind","out","cat","餐饮","value",125,"day",day,"note",i%100==0?"needle54 periodic":"ordinary54 sample"));
      JSONObject raw=Core.obj("version",1,"hidden",false,"accounts",new JSONArray().put(Core.obj("id","qa54cash","start",day,"name","QA performance","base",10000000,"style",2)),"rows",rows,"budgets",new JSONObject());
      byte[] fixture=raw.toString().getBytes(StandardCharsets.UTF_8);
      Core.ask(Core.obj("op","preview","today",day),fixture);Core.save(a,Core.obj("op","apply","replace",true),fixture);
      t.ui(()->a.refresh(false));t.await("10k fixture committed through real apply",()->!a.saving&&a.data.optInt("rowCount")==COUNT&&a.data.optLong("exp")==COUNT*125L);
      return;
    }
    t.ui(()->t.check(a.data.optInt("rowCount")==COUNT&&a.byId.size()==1&&a.byId.containsKey("qa54cash")&&a.data.optLong("exp")==COUNT*125L));
    byte[] before=Vault.read(Vault.file(a));t.ui(()->a.go(1));t.await("large history first page",()->a.page==1&&a.displayedRequest!=null&&a.displayedRequest.optInt("limit")==40&&a.detail.rows.size()==40);
    t.ui(a::search);t.ui(()->{EditText e=t.hint(t.top(),Lang.t("输入关键词"));t.check(e!=null);e.setText("needle54");});
    long begin=SystemClock.elapsedRealtimeNanos();t.tap(Lang.t("查找"));
    t.await("search finds 100 real posted rows",()->a.query.equals("needle54")&&a.data.optInt("matches")==100&&a.detail.rows.size()==40);
    long search=(SystemClock.elapsedRealtimeNanos()-begin)/1_000_000L;
    HandlerThread thread=new HandlerThread("qa54-frames");thread.start();Handler handler=new Handler(thread.getLooper());
    List<Long> durations=Collections.synchronizedList(new ArrayList<>());int[] dropped={0};
    // Retain TOTAL_DURATION for comparison with previous builds. Independent phase
    // percentiles are diagnostic, not additive, and software AVD GPU/host timing
    // is not equivalent to time spent by the physical phone's UI thread.
    final int[] ids={FrameMetrics.UNKNOWN_DELAY_DURATION,FrameMetrics.INPUT_HANDLING_DURATION,
        FrameMetrics.ANIMATION_DURATION,FrameMetrics.LAYOUT_MEASURE_DURATION,
        FrameMetrics.DRAW_DURATION,FrameMetrics.SYNC_DURATION,FrameMetrics.COMMAND_ISSUE_DURATION,
        FrameMetrics.SWAP_BUFFERS_DURATION};
    final String[] names={"unknownDelay","input","animation","layoutMeasure","draw","sync","commands","swap"};
    final List<long[]> phases=new ArrayList<>();
    Window.OnFrameMetricsAvailableListener listener=(window,metrics,drop)->{
      long n=metrics.getMetric(FrameMetrics.TOTAL_DURATION);
      if(n>0){long[] frame=new long[ids.length+1];for(int i=0;i<ids.length;i++)frame[i]=metrics.getMetric(ids[i]);
        frame[ids.length]=Build.VERSION.SDK_INT>=31?metrics.getMetric(FrameMetrics.GPU_DURATION):-1;
        synchronized(durations){durations.add(n);phases.add(frame);}}
      synchronized(dropped){dropped[0]+=drop;}
    };
    int[] maxOffset={0};try{
      t.ui(()->a.getWindow().addOnFrameMetricsAvailableListener(listener,handler));CountDownLatch done=new CountDownLatch(1);
      t.ui(()->{Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback(){long first=-1;public void doFrame(long ts){
        if(first<0)first=ts;long elapsed=(ts-first)/1000000L;int range=Math.max(0,a.scroll.getChildAt(0).getHeight()-a.scroll.getHeight());
        double period=Math.min(2.0,elapsed/1200.0),frac=period<1?period:2.0-period;a.scroll.scrollTo(0,(int)(range*frac));maxOffset[0]=Math.max(maxOffset[0],a.scroll.getScrollY());
        if(elapsed>=2400)done.countDown();else Choreographer.getInstance().postFrameCallback(this);
      }});});
      t.check(done.await(14,TimeUnit.SECONDS));Thread.sleep(200);
    }finally{t.ui(()->a.getWindow().removeOnFrameMetricsAvailableListener(listener));thread.quitSafely();}
    List<Long> times; synchronized(durations){times=new ArrayList<>(durations);}Collections.sort(times);
    t.check(maxOffset[0]>0&&times.size()>=10);Debug.MemoryInfo mem=new Debug.MemoryInfo();Debug.getMemoryInfo(mem);
    long p50=times.get((times.size()-1)/2),p95=times.get((int)Math.ceil(times.size()*.95)-1);
    int slow=0;for(long n:times)if(n>16_666_667L)slow++;
    t.check(Arrays.equals(before,Vault.read(Vault.file(a))));
    JSONObject report=Core.obj("syntheticRows",COUNT,"launchToLedgerReadyMs",readyMs,"submitTo100MatchesMs",search,"frameSamples",times.size(),"framesOver16_67ms",slow,"p50FrameUs",p50/1000,"p95FrameUs",p95/1000,"listenerDroppedReports",dropped[0],"actualScrollPx",maxOffset[0],"appPssKiB",mem.getTotalPss(),"ledgerFileBytes",before.length);
    JSONObject phaseUs=new JSONObject();
    synchronized(durations){
      for(int i=0;i<=ids.length;i++){
        ArrayList<Long> samples=new ArrayList<>();for(long[] frame:phases)if(frame[i]>=0)samples.add(frame[i]);
        if(samples.isEmpty())continue;Collections.sort(samples);int size=samples.size();
        phaseUs.put(i==ids.length?"gpu":names[i],Core.obj("samples",size,"p50",samples.get((size-1)/2)/1000L,"p95",samples.get((int)Math.ceil(size*.95)-1)/1000L));
      }
    }
    report.put("phaseUs",phaseUs);
    try(java.io.FileOutputStream out=new java.io.FileOutputStream(new File(a.getExternalFilesDir(null),"qa54-performance.json"))){out.write(report.toString().getBytes(StandardCharsets.UTF_8));}
    android.util.Log.i("NeverLeakSyntheticQA","PERF54 "+report);t.shot("b54-performance-search");
  }
}

