package app.neverleak.android;

/** Pure policy shared by both UI entry points. No account, amount, currency selection or device ID in GET. */
final class FxPolicy {
  static final String ENDPOINT="https://open.er-api.com/v6/latest/CNY";
  static final long HOUR=3600000L,DAY=24*HOUR;
  static boolean enabled(Boolean explicit){return explicit==null||explicit;}
  static boolean expired(long now,long published,long next){return published<=0||now<published-HOUR||now>=(next>published?next:published+DAY);}
  static boolean due(boolean enabled,boolean manual,long now,long published,long next,long attempted){
    if(!enabled)return false;
    if(attempted>0 && Math.abs(now-attempted)<HOUR)return false;
    return manual||expired(now,published,next);
  }
  static boolean accept(boolean enabled,long expected,long current,long oldStamp,long newStamp){return enabled&&expected==current&&newStamp>=oldStamp;}
  private FxPolicy(){}
}
