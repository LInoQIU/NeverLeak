package app.neverleak.android;

/** Pure, deterministic checks for dark/light/system mappings and legibility. Run on the host. */
public final class Theme53PaletteCases {
    static int n;
    static void ok(boolean v,String why){if(!v)throw new AssertionError(why);n++;}
    static void con(int fg,int bg,double min,String pair){double actual=Theme53Palette.contrast(fg,bg);ok(actual>=min,pair+" contrast="+actual);}
    public static void main(String[] args){
        Theme53Palette dark=Theme53Palette.DARK,light=Theme53Palette.LIGHT;
        for(String option:new String[]{null,"","unknown","sea"}){
            ok(Theme53Palette.resolve(option,false)==dark,"old preference in daylight");
            ok(Theme53Palette.resolve(option,true)==dark,"old preference at night");
        }
        ok(Theme53Palette.resolve("system",true)==dark,"system dark");
        ok(Theme53Palette.resolve("system",false)==light,"system light");
        ok(Theme53Palette.resolve("mist",true)==light&&Theme53Palette.resolve("mist",false)==light,"forced mist");
        ok("sea".equals(Theme53Palette.normalized("future")),"unknown mode default");
        ok(dark.bg==0xff151f29&&dark.primary==0xff1573bd&&dark.selected==0xff204464,"preserve Build52");
        for(Theme53Palette p:new Theme53Palette[]{light,dark}){
            for(int bg:new int[]{p.bg,p.panel,p.field,p.selected}){
                con(p.text,bg,4.5,"main text");con(bg==p.selected?p.selectedSubtitle():p.sub,bg,4.5,"actual subtitle ink on surface");con(p.sky,bg,4.5,"secondary action");
            }
            con(0xffffffff,p.primary,4.5,"primary button");
        }
        for(int bg:new int[]{light.bg,light.panel,light.field,light.selected}){
            con(light.dim,bg,4.5,"light supporting ink");con(light.red,bg,4.5,"negative");con(light.mint,bg,4.5,"income");
            con(light.amber,bg,4.5,"warning");con(light.purple,bg,4.5,"move");
        }
        for(int c:new int[]{0xffff8425,0xff3978ff,0xfff456b2,0xffac7855,0xff737bff,0xff9959f4,0xfff34241,0xffae2959,0xff36caff}){
            con(Theme53Palette.inkOnMist(c),light.field,4.5,"standalone category ink");
        }
        con(light.text,0xffd4e5f7,4.5,"liquid hero on light");con(0xff194974,0xffc8ddf4,4.5,"hero metadata");
        System.out.println("PASS Theme53PaletteCases "+n+" checks");
    }
}
