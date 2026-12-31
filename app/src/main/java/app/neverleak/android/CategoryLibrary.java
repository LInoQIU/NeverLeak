package app.neverleak.android;

import static app.neverleak.android.Core.*;
import static app.neverleak.android.Ui.*;
import static app.neverleak.android.Forms.*;

import android.app.Dialog;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.*;

// Keys are opaque. Only the view layer substitutes labels, even for old built-in rows.
final class CategoryLibrary {
  final Forms a;
  CategoryLibrary(Forms a) { this.a = a; }
  static final String[] ICONS = {"餐饮","交通","购物","居家","娱乐","健康","学习","人情",
      "旅行","数字服务","校园","工资","红包","理财","star","wallet","target","clock"};

  JSONObject index(String type) {
    JSONObject all = a.data == null ? null : a.data.optJSONObject("library");
    return all == null ? null : all.optJSONObject(type);
  }

  JSONObject item(String type, String key) {
    JSONObject map = index(type);
    return map == null ? null : map.optJSONObject(key);
  }

  String name(String type, String key) {
    if(type.equals("out")&&key.equals("~fxfee"))return FxUi.tr("转账手续费","Transfer fees");
    JSONObject c = item(type, key);
    String leaf = key.substring(key.indexOf('·') + 1);
    // Localize only an unmodified built-in key; an identically named custom item is still user text.
    if (c != null && (leaf.startsWith("@") || !leaf.equals(c.optString("name")))) return c.optString("name");
    if (leaf.startsWith("@")) return Lang.t("未知分类");
    return !Lang.en && leaf.equals("AI服务") ? "AI 服务" : Lang.t(leaf);
  }

  String detailsLabel(String type, String key) {
    String group = parentCat(key);
    List<String> tags = new ArrayList<>();
    for (String tag : detailsOf(key)) tags.add(name(type, group + "·" + tag));
    return String.join(Lang.en ? ", " : "、", tags);
  }

  String title(String type,String key){
    String details=detailsLabel(type,key);
    return name(type,parentCat(key)) + (details.isEmpty() ? "" : Lang.either("·"," · ") + details);
  }

  boolean hidden(String type, String key) {
    JSONObject c = item(type, key);
    return c != null && c.optBoolean("hidden");
  }

  boolean available(String type, String key) {
    String root = parentCat(key);
    if (hidden(type, root) || root.startsWith("@") && item(type, root) == null) return false;
    for (String tag : detailsOf(key)) {
      String path = root + "·" + tag;
      if (hidden(type, path) || tag.startsWith("@") && item(type, path) == null) return false;
    }
    return true;
  }

  String glyph(String type, String key) {
    if(key.equals("~fxfee"))return "sync";
    key = parentCat(key);
    JSONObject c = item(type, key);
    if (c != null && !c.optString("icon").isEmpty()) return c.optString("icon");
    return key.startsWith("@") ? "star" : key;
  }

  int color(String type, String key, int fallback) {
    key = parentCat(key);
    JSONObject c = item(type, key);
    int tint = c == null ? 0 : c.optInt("color");
    return tint == 0 ? fallback : tint;
  }

  int rank(String type, String key) {
    JSONObject c = item(type, key);
    int r = c == null ? 0 : c.optInt("rank");
    return r == 0 ? Integer.MAX_VALUE : r;
  }

  List<String> keys(String type, String parent, boolean includeHidden) {
    String prefix = parent.isEmpty() ? "" : parent + "·";
    JSONArray builtins = parent.isEmpty() ? a.data.optJSONArray(type + "Cats")
        : a.data.optJSONObject("catalog").optJSONObject(type).optJSONArray(parent);
    List<String> ids = new ArrayList<>();
    if (builtins != null) for (int i = 0; i < builtins.length(); i++)
      ids.add(prefix + builtins.optString(i));
    JSONObject map = index(type);
    if (map != null) for (Iterator<String> it = map.keys(); it.hasNext();) {
      String id = it.next();
      if (id.startsWith(prefix + "@") && id.indexOf('·', prefix.length()) < 0) ids.add(id);
    }
    if (!includeHidden) ids.removeIf(id -> hidden(type, id));
    ids.sort(Comparator.comparingInt(id -> rank(type, id)));
    return ids;
  }

  void write(JSONObject event, Runnable after) {
    Dialog owner = a.sheet, child = a.picker;
    a.work(() -> {
      Core.save(a, event, EMPTY);
      return true;
    }, saved -> a.refresh(false, () -> {
      if (owner != a.sheet || child != a.picker) return;
      a.closePicker();
      after.run();
    }), a::note);
  }

  void order(String type, String parent, List<String> ids, boolean reset) {
    write(obj("op","categoryOrder","kind",type,"parent",parent,"ids",new JSONArray(ids),
        "reset",reset), () -> manage(type, parent));
  }

  void manage(String type, String parent) {
    boolean roots = parent.isEmpty();
    LinearLayout body = a.col();
    if (roots) {
      a.columns(body, 2, 2, i -> a.chip(Lang.t(TITLES[i]), type.equals(TYPES[i]),
          () -> manage(TYPES[i], "")), 42);
    } else {
      a.full(body, a.line("left", SKY, Lang.t("返回全部大类"), "", () -> manage(type, "")));
    }
    String noun = roots ? Lang.t("大类") : Lang.t("细分");
    List<String> ids = keys(type, parent, true);
    LinearLayout actions = a.row();
    a.grow(actions, a.one(Lang.t("长按拖动排序"), 13, SUB, false), 46);
    a.add(actions, a.chip(Lang.t("恢复默认排列"), false, () -> order(type, parent, ids, true)), H, 40);
    a.full(body, actions);
    Runnable reload = () -> manage(type, parent);
    for (String id : ids) {
      boolean off = hidden(type, id);
      LinearLayout line = a.row();
      a.add(line, a.tile(glyph(type, id), a.colorFor(type, id), 32), 32, 32);
      a.space(line, 10);
      TextView label = a.one(name(type, id), 15, off ? SUB : TEXT, true);
      label.setAlpha(off ? .6f : 1f);
      a.grow(line, label, 54);
      if (roots) {
        TextView sub = a.one(Lang.t("细分 ›"), 13, SKY, true);
        a.add(line, a.act(sub, () -> manage(type, id)), Lang.en ? 89 : 58, 48);
      }
      a.add(line, a.chip(off ? Lang.t("恢复") : Lang.t("隐藏"), off, () -> {
        JSONObject entry = fields(type, id);
        put(entry, "hidden", !off);
        write(change(type, id, entry), reload);
      }), H, 36);
      a.act(line, () -> edit(type, parent, id, key -> reload.run()));
      line.setOnLongClickListener(v -> v.startDragAndDrop(null, new View.DragShadowBuilder(v), id, 0));
      line.setOnDragListener((v,e) -> {
        if (!(e.getLocalState() instanceof String) || !ids.contains(e.getLocalState())) return false;
        switch (e.getAction()) {
          case DragEvent.ACTION_DRAG_ENTERED: v.setBackground(a.box(SELECTED, 12, 0)); break;
          case DragEvent.ACTION_DRAG_EXITED:
          case DragEvent.ACTION_DRAG_ENDED: v.setBackground(null); break;
          case DragEvent.ACTION_DROP:
            String source = (String)e.getLocalState();
            if (!source.equals(id)) {
              List<String> next = new ArrayList<>(ids);
              next.remove(source);
              next.add(ids.indexOf(id), source);
              order(type, parent, next, false);
            }
            break;
        }
        return true;
      });
      a.full(body, line);
      a.divider(body);
    }
    if (ids.isEmpty()) a.hint(body, Lang.t("还没有细分，可以直接记录大类。"));
    a.hint(body, Lang.t("隐藏分类不会删除以前的流水。恢复含自定义分类设置的备份，需要 Build 49 或更新版本。"));
    a.panel(roots ? Lang.t("分类管理") : name(type, parent) + Lang.t(" · 细分"), body, Lang.t("新建") + noun,
        () -> edit(type, parent, "", key -> reload.run()));
  }

  JSONObject fields(String type, String id) {
    JSONObject old = item(type, id);
    return old == null ? obj("name",id.substring(id.indexOf('·')+1),"alias","","icon","","color",0,"rank",0,"hidden",false)
        : obj("name",old.optString("name"),"alias",old.optString("alias"),"icon",old.optString("icon"),
            "color",old.optInt("color"),"rank",old.optInt("rank"),"hidden",old.optBoolean("hidden"));
  }

  JSONObject change(String type, String id, JSONObject c) {
    return obj("op","category","kind",type,"id",id,"item",c);
  }

  void edit(String type, String parent, String id, Consumer<String> saved) {
    boolean fresh = id.isEmpty();
    String key = fresh ? (parent.isEmpty() ? "" : parent + "·") + "@" + uuid() : id;
    JSONObject c = fields(type, id);
    LinearLayout body = a.col();
    String rawName=c.optString("name");
    String shownName=fresh ? "" : name(type,id);
    EditText name = a.edit(Lang.t("分类名称"), shownName, 16);
    if(!fresh && shownName.length()>16){name.setFilters(new android.text.InputFilter[0]);name.setText(shownName);name.setSelection(name.length());}
    EditText alias = a.edit(Lang.t("搜索别名（选填，用空格分隔）"), c.optString("alias"), 100);
    if (parent.isEmpty()) {
      a.full(body, name);
    } else {
      LinearLayout line = a.row();
      a.add(line, a.tile(glyph(type, parent), a.colorFor(type, parent), 38), 38, 38);
      a.space(line, 10);
      a.grow(line, name, H);
      a.full(body, line);
    }
    a.space(body, 8);
    a.full(body, alias);
    if (parent.isEmpty()) {
      a.label(body, Lang.t("图标与颜色"));
      LinearLayout palette = a.col();
      int[] colors = {0, SKY, AMBER, RED, PURPLE, 0xfff456b2, type.equals("in") ? MINT : 0xff737bff};
      Runnable redraw = new Runnable() {
        public void run() {
          palette.removeAllViews();
          int tint = c.optInt("color");
          a.columns(palette, 6, ICONS.length, i -> {
            String icon = ICONS[i];
            boolean on = icon.equals(c.optString("icon"));
            ImageView v = a.icon(icon, 22, tint == 0 ? SKY : tint);
            v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            v.setContentDescription(Lang.t("图标 ") + Lang.t(icon));
            v.setSelected(on);
            v.setBackground(a.box(on ? SELECTED : FIELD, 12, on ? SKY : 0));
            return a.act(v, () -> { put(c,"icon",on ? "" : icon); run(); });
          }, 44);
          a.space(palette, 10);
          a.columns(palette, colors.length, colors.length, i -> {
            int color = colors[i];
            boolean on = color == tint;
            TextView swatch = a.one(i == 0 ? Lang.t("默认") : on ? "✓" : "", 12, i == 0 ? TEXT : BG, true);
            swatch.setGravity(Gravity.CENTER);
            swatch.setSelected(on);
            swatch.setContentDescription(new String[]{Lang.t("默认"),Lang.t("蓝"),Lang.t("橙"),Lang.t("红"),Lang.t("紫"),Lang.t("粉"),type.equals("in") ? Lang.t("绿") : Lang.t("靛蓝")}[i]);
            swatch.setBackground(a.box(i == 0 ? FIELD : color, 18, on ? TEXT : 0));
            return a.act(swatch, () -> { put(c,"color",color); run(); });
          }, 36);
        }
      };
      redraw.run();
      a.full(body, palette);
    }
    a.space(body, 12);
    if (!fresh) a.full(body, a.line("sync", AMBER, Lang.t("合并到其他分类"), Lang.t("先预览，再确认"),
        () -> targets(type, parent, id)));
    if (!fresh && id.substring(id.indexOf('·') + 1).startsWith("@"))
      a.full(body, a.line("trash", RED, Lang.t("删除分类"), Lang.t("只能删除未使用、且没有子分类的自建分类"),
          () -> a.confirm(Lang.t("删除分类"), Lang.t("删除「") + title(type,id) + Lang.t("」？已有关联流水时请改用隐藏或合并。"),
              Lang.t("删除"), () -> write(obj("op","categoryDelete","kind",type,"id",id),
                  () -> manage(type,parent)))));
    if (index(type) == null || index(type).length() == 0)
      a.hint(body, Lang.t("分类设置随备份保存，读取需要 Build 49 或更新版本。"));
    String noun = parent.isEmpty() ? Lang.t("大类") : Lang.t("细分");
    a.showPanel((fresh ? Lang.t("新建") : Lang.t("编辑")) + noun +
        (parent.isEmpty() ? type.equals("in") ? Lang.t(" · 收入") : Lang.t(" · 支出") : " · " + name(type,parent)),
        body, null, fresh ? Lang.t("创建分类") : Lang.t("保存分类"), () -> {
          String entered=name.getText().toString().trim();
          put(c,"name", !fresh && entered.equals(shownName) ? rawName : entered);
          put(c,"alias",alias.getText().toString().trim());
          write(change(type,key,c), () -> saved.accept(key));
        }, true);
  }

  void targets(String type, String parent, String source) {
    LinearLayout body = a.col();
    List<String> ids = keys(type, parent, false);
    ids.remove(source);
    if (ids.isEmpty()) { a.note(Lang.t("请先添加同级分类")); return; }
    for (String id : ids) a.full(body, a.line(glyph(type,id),a.colorFor(type,id),name(type,id),"", () -> {
      Dialog owner = a.picker;
      JSONObject q = obj("op","categoryPreview","kind",type,"id",source,"to",id);
      a.work(() -> ask(q, EMPTY), report -> {
        if (owner != a.picker) return;
        StringBuilder message = new StringBuilder(title(type,source) + " → " + title(type,id))
            .append(Lang.either("\n涉及 ","\nIncludes ")).append(Lang.entries(report.optInt("count"))).append(Lang.either("，合计 ¥ ",", total CNY "))
            .append(a.cash(report.optLong("amount")));
        if (report.optInt("planCount")>0) {
          message.append(Lang.either("\n涉及未来计划：","\nFuture plans affected: ")).append(report.optInt("planCount"));
          JSONArray examples=report.optJSONArray("planExamples");
          if(examples!=null)for(int i=0;i<Math.min(5,examples.length());i++){
            JSONObject p=examples.optJSONObject(i);if(p!=null)message.append("\n  · ").append(p.optString("name"));
          }
        }
        if(report.optInt("unpriced")>0)message.append("\n").append(FxUi.excludedEntries(report.optInt("unpriced")));
        if (report.optInt("count") > 5) message.append(Lang.t("（下列为其中 5 笔）"));
        JSONArray rows = report.optJSONArray("examples");
        for (int i=0; i<rows.length(); i++) {
          JSONArray row = rows.optJSONArray(i);
          message.append("\n").append(row.optString(0)).append("  ").append(row.optString(1))
              .append("  ").append(row.isNull(2)?FxUi.tr("缺历史汇率","Missing posting rate"):Lang.cny()+a.cash(row.optLong(2)));
        }
        message.append(Lang.t("\n合并前自动保存快照，原分类将隐藏。"));
        a.confirm(Lang.t("确认合并分类"), message.toString(), Lang.t("确认合并"), () -> {
          put(q,"proof",report.optString("proof"));
          put(q,"op","categoryMerge");
          write(q, () -> manage(type,parent));
        });
      }, a::note);
    }));
    a.showPanel(Lang.t("选择合并目标"),body,null,null,null,true);
  }
}
