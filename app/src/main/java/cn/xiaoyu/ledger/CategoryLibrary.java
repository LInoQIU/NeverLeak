package cn.xiaoyu.ledger;

import static cn.xiaoyu.ledger.Core.*;
import static cn.xiaoyu.ledger.Ui.*;
import static cn.xiaoyu.ledger.Forms.*;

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
  static final String[] MODES = {"简洁", "标准", "精细"};
  static final String[] ICONS = {"餐饮","交通","购物","居家","娱乐","健康","学习","人情",
      "旅行","数字服务","校园","工资","红包","理财","star","wallet","target","clock"};
  int mode() { return Vault.prefs(a).getInt("detailMode", 1); }

  JSONObject index(String type) {
    JSONObject all = a.data == null ? null : a.data.optJSONObject("library");
    return all == null ? null : all.optJSONObject(type);
  }

  JSONObject item(String type, String key) {
    JSONObject map = index(type);
    return map == null ? null : map.optJSONObject(key);
  }

  String name(String type, String key) {
    JSONObject c = item(type, key);
    if (c != null) return c.optString("name");
    String leaf = key.substring(key.indexOf('·') + 1);
    return leaf.startsWith("@") ? "未知分类" : leaf;
  }

  String title(String type, String key) {
    String group = parentCat(key);
    List<String> tags = new ArrayList<>();
    for (String tag : detailsOf(key)) tags.add(name(type, group + "·" + tag));
    return name(type, group) + (tags.isEmpty() ? "" : "·" + String.join("、", tags));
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
      a.columns(body, 2, 2, i -> a.chip(TITLES[i], type.equals(TYPES[i]),
          () -> manage(TYPES[i], "")), 42);
      a.label(body, "记账时选择大类后");
      a.columns(body, 3, 3, i -> a.chip(MODES[i], mode() == i, () -> {
        Vault.prefs(a).edit().putInt("detailMode", i).apply();
        manage(type, "");
      }), 42);
      a.hint(body, new String[]{"收起细分，需要时点「更多」", "展示常用细分，可直接记大类",
          "自动打开完整面板，可以只记大类"}[mode()]);
    } else {
      a.full(body, a.line("left", SKY, "返回全部大类", "", () -> manage(type, "")));
    }
    String noun = roots ? "大类" : "细分";
    List<String> ids = keys(type, parent, true);
    LinearLayout actions = a.row();
    a.grow(actions, a.one("长按拖动排序", 13, SUB, false), 46);
    a.add(actions, a.chip("恢复默认排列", false, () -> order(type, parent, ids, true)), H, 40);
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
        TextView sub = a.one("细分 ›", 13, SKY, true);
        a.add(line, a.act(sub, () -> manage(type, id)), 58, 48);
      }
      a.add(line, a.chip(off ? "恢复" : "隐藏", off, () -> {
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
    if (ids.isEmpty()) a.hint(body, "还没有细分，可以直接记录大类。");
    a.hint(body, "隐藏后仍可查历史。修改分类后的备份需要 Build 49 或更新版本。");
    a.panel(roots ? "分类管理" : name(type, parent) + " · 细分", body, "新建" + noun,
        () -> edit(type, parent, "", key -> reload.run()));
  }

  JSONObject fields(String type, String id) {
    JSONObject old = item(type, id);
    return old == null ? obj("name",name(type,id),"alias","","icon","","color",0,"rank",0,"hidden",false)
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
    EditText name = a.edit("分类名称", c.optString("name"), 16);
    EditText alias = a.edit("关联词，用空格分开（可选）", c.optString("alias"), 100);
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
      a.label(body, "图标与颜色");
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
            v.setContentDescription("图标 " + icon);
            v.setSelected(on);
            v.setBackground(a.box(on ? SELECTED : FIELD, 12, on ? SKY : 0));
            return a.act(v, () -> { put(c,"icon",on ? "" : icon); run(); });
          }, 44);
          a.space(palette, 10);
          a.columns(palette, colors.length, colors.length, i -> {
            int color = colors[i];
            boolean on = color == tint;
            TextView swatch = a.one(i == 0 ? "默认" : on ? "✓" : "", 12, i == 0 ? TEXT : BG, true);
            swatch.setGravity(Gravity.CENTER);
            swatch.setSelected(on);
            swatch.setContentDescription(new String[]{"默认","蓝","橙","红","紫","粉",type.equals("in") ? "绿" : "靛蓝"}[i]);
            swatch.setBackground(a.box(i == 0 ? FIELD : color, 18, on ? TEXT : 0));
            return a.act(swatch, () -> { put(c,"color",color); run(); });
          }, 36);
        }
      };
      redraw.run();
      a.full(body, palette);
    }
    a.space(body, 12);
    if (!fresh) a.full(body, a.line("sync", AMBER, "合并到其他分类", "先预览，再确认",
        () -> targets(type, parent, id)));
    if (!fresh && id.substring(id.indexOf('·') + 1).startsWith("@"))
      a.full(body, a.line("trash", RED, "删除分类", "仅限未使用且没有下属细分的自建项",
          () -> a.confirm("删除分类", "删除「" + title(type,id) + "」？已有关联流水时请改用隐藏或合并。",
              "删除", () -> write(obj("op","categoryDelete","kind",type,"id",id),
                  () -> manage(type,parent)))));
    if (index(type) == null || index(type).length() == 0)
      a.hint(body, "分类设置随备份保存，读取需要 Build 49 或更新版本。");
    String noun = parent.isEmpty() ? "大类" : "细分";
    a.showPanel((fresh ? "新建" : "编辑") + noun +
        (parent.isEmpty() ? type.equals("in") ? " · 收入" : " · 支出" : " · " + name(type,parent)),
        body, null, fresh ? "创建分类" : "保存分类", () -> {
          put(c,"name",name.getText().toString().trim());
          put(c,"alias",alias.getText().toString().trim());
          write(change(type,key,c), () -> saved.accept(key));
        }, true);
  }

  void targets(String type, String parent, String source) {
    LinearLayout body = a.col();
    List<String> ids = keys(type, parent, false);
    ids.remove(source);
    if (ids.isEmpty()) { a.note("请先添加同级分类"); return; }
    for (String id : ids) a.full(body, a.line(glyph(type,id),a.colorFor(type,id),name(type,id),"", () -> {
      Dialog owner = a.picker;
      JSONObject q = obj("op","categoryPreview","kind",type,"id",source,"to",id);
      a.work(() -> ask(q, EMPTY), report -> {
        if (owner != a.picker) return;
        StringBuilder message = new StringBuilder(title(type,source) + " → " + title(type,id))
            .append("\n涉及 ").append(report.optInt("count")).append(" 笔，合计 ¥ ")
            .append(a.cash(report.optLong("amount")));
        if (report.optInt("count") > 5) message.append("（下列为其中 5 笔）");
        JSONArray rows = report.optJSONArray("examples");
        for (int i=0; i<rows.length(); i++) {
          JSONArray row = rows.optJSONArray(i);
          message.append("\n").append(row.optString(0)).append("  ").append(row.optString(1))
              .append("  ¥ ").append(a.cash(row.optLong(2)));
        }
        message.append("\n合并前自动保存快照，原分类将隐藏。");
        a.confirm("确认合并分类", message.toString(), "确认合并", () -> {
          put(q,"proof",report.optString("proof"));
          put(q,"op","categoryMerge");
          write(q, () -> manage(type,parent));
        });
      }, a::note);
    }));
    a.showPanel("选择合并目标",body,null,null,null,true);
  }
}
