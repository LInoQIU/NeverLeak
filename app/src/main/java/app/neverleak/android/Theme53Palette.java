package app.neverleak.android;

/** UI-only palettes. No Android, storage, or financial dependencies in color selection. */
final class Theme53Palette {
    static final String SEA = "sea", SYSTEM = "system", MIST = "mist";
    static final Theme53Palette DARK = new Theme53Palette(
        0xff151f29,0xff1f2c39,0xff2b3a49,0xff304151,0xfff5f9ff,0xff9caec0,0xff8a9fb3,
        0xff36a9fa,0xff60baff,0xff50d8a0,0xffffb65b,0xffff767e,0xffb39aff,0xff229bec,0xff1573bd,0xff204464);
    static final Theme53Palette LIGHT = new Theme53Palette(
        0xfff2f6fa,0xffffffff,0xffe7eff6,0xffbdccd8,0xff152c3d,0xff41596d,0xff4d6679,
        0xff1265a4,0xff095c99,0xff076a48,0xff865200,0xffac2941,0xff67508d,0xff126bab,0xff1466a6,0xffd6eaf9);
    final int bg,panel,field,edge,text,sub,dim,blue,sky,mint,amber,red,purple,action,primary,selected;
    private Theme53Palette(int b,int p,int f,int e,int t,int s,int d,int bl,int sk,int g,int am,int r,int v,int a,int pr,int sel){
        bg=b;panel=p;field=f;edge=e;text=t;sub=s;dim=d;blue=bl;sky=sk;mint=g;amber=am;red=r;purple=v;action=a;primary=pr;selected=sel;
    }
    int selectedSubtitle(){return this==DARK?0xffa7d9ff:sky;}
    static String normalized(String mode){return MIST.equals(mode)||SYSTEM.equals(mode)?mode:SEA;}
    static Theme53Palette resolve(String mode,boolean systemNight){
        return MIST.equals(mode)||(SYSTEM.equals(mode)&&!systemNight)?LIGHT:DARK;
    }
    private static double channel(int n){double f=n/255.0;return f<=0.04045?f/12.92:Math.pow((f+.055)/1.055,2.4);}
    private static double luminance(int c){return .2126*channel((c>>>16)&255)+.7152*channel((c>>>8)&255)+.0722*channel(c&255);}
    static double contrast(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    static int blend(int a,int b,float w){
        w=Math.max(0f,Math.min(1f,w));float n=1f-w;
        return 0xff000000|(Math.round(((a>>16)&255)*n+((b>>16)&255)*w)<<16)
            |(Math.round(((a>>8)&255)*n+((b>>8)&255)*w)<<8)|Math.round((a&255)*n+(b&255)*w);
    }
    /** Keep the category hue; only adjust decorative ink drawn on a light field, not stored catalog colors. */
    static int inkOnMist(int c){
        if((c>>>24)!=255)return c;
        int result=c;
        for(int i=0;i<16&&contrast(result,LIGHT.field)<4.5;i++)result=blend(result,0xff172a3a,.12f);
        return result;
    }
}
