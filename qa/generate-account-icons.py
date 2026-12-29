"""Redraw the bundled original 24dp account symbols, using only local geometry."""
from pathlib import Path
from xml.sax.saxutils import quoteattr
ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "app/src/main/res/drawable"
MOTIFS = {
  "debit": "M2,5 H22 V19 H2 Z M5,9 H10 V12 H5 Z M14,12 H20 M17,9 L20,12 L17,15",
  "other": "M4,5 H20 Q21,5 21,7 V17 Q21,19 19,19 H5 Q3,19 3,17 V7 Q3,5 4,5 Z M7,12 h.35 M11.8,12 h.35 M16.6,12 h.35",
  "icbc": "M19,6 A9,9 0,1 0,19,18 M7,8 H17 M12,8 V16 M7,16 H17",
  "abc": "M12,21 V6 M12,15 C7,16 4,13 4,9 C8,9 11,11 12,14 M12,12 C17,12 20,9 20,5 C16,5 13,7 12,10 M12,8 Q9,5 12,2 Q15,5 12,8",
  "boc": "M12,3 A9,9 0,1 0,12.01,3 M9,9 H15 V15 H9 Z M12,3 V9 M12,15 V21",
  "ccb": "M19,6 L12,3 L3,12 L12,21 L20,13 H12 L9,10",
  "cmb": "M3,7 Q7,8 10,12 L12,17 L14,12 Q17,8 21,7 M5,4 Q10,5 12,11 Q15,5 19,4 M8,19 H16",
  "bcm": "M3,17 L14,5 M9,18 L20,6 M4,12 L10,5 M15,19 L20,13",
  "psbc": "M3,8 H16 L20,11 L15,15 H10 L7,19 M3,12 H13 M6,5 H16",
  "hsbc": "M2,12 L7,6 L12,12 L7,18 Z M12,12 L17,6 L22,12 L17,18 Z M7,6 H17 M7,18 H17",
  "hsb": "M3,18 H21 L16,9 L13,13 L10,5 Z M7,15 L10,11",
  "esun": "M2,18 L8,10 L10,13 L14,5 L22,18 Z M11,14 L14,10 L17,14",
  "chase": "M8,3 H15 L21,9 V16 L15,21 H8 L3,16 V9 Z M8,9 H15 V16 H8 Z M8,3 V9 M15,9 H21 M15,16 V21 M3,16 H8",
  "citi": "M3,11 Q12,1 21,11 M8,12 C3,12 3,18 8,18 M11,12 V18 M14,12 H19 M16.5,10 V18 M21,13 V18",
  "bofa": "M3,15 L10,11 L13,13 L6,17 Z M8,19 L15,15 M10,7 L13,5 L21,9 L18,11 Z M6,9 L8,8 L15,12",
  "rbc": "M4,4 H20 V13 Q19,18 12,21 Q5,18 4,13 Z M8,10 L10,12 L12,7 L14,12 L17,10 L15,15 H9 Z",
  "db": "M4,4 H20 V20 H4 Z M8,16 L16,8",
  "santander": "M12,2 C14,7 10,8 12,12 C8,11 7,8 9,5 M16,6 C18,10 14,11 15,14 M7,12 C1,13 3,19 12,19 C20,19 23,14 18,13",
  "ing": "M4,17 L6,11 L11,10 L14,6 L19,5 L21,9 L17,11 L17,17 M6,17 L8,20 M15,17 L16,20 M5,12 Q2,10 4,7",
  "mufg": "M11,4 A8,8 0,1 0,11.01,4 M15,5 A6,7 0,1 0,15.01,5",
  "smbc": "M3,15 L14,4 L12,11 H20 L9,21 L11,15 Z",
  "mizuho": "M3,16 L7,8 L12,15 L17,8 L21,16 M3,6 Q12,2 21,6",
  "kb": "M3,18 L10,5 M4,12 L11,15 M13,5 L10,13 L20,8 L14,14 L20,17",
  "dbs": "M12,3 L15,9 L21,12 L15,15 L12,21 L9,15 L3,12 L9,9 Z M6,6 L18,18 M18,6 L6,18",
  "ocbc": "M2,18 Q8,21 12,18 Q16,21 22,18 M5,15 H20 L17,17 H8 Z M12,3 V14 H5 Z M15,6 L20,14 H15 Z",
  "uob": "M4,5 V16 Q4,20 8,20 Q12,20 12,16 V5 M15,5 V19 M19,5 V19",
  "maybank": "M3,17 L5,7 L9,9 L12,5 L17,6 L21,11 L17,17 L11,19 Z M8,11 L11,12 M14,9 L17,10 M10,15 L13,16 L16,14",
  "nubank": "M3,17 V10 Q6,6 9,9 V17 M13,8 V15 Q16,20 20,15 V8",
  "qnb": "M12,3 L14,9 L20,6 L16,12 L21,15 L15,15 L13,21 L10,15 L4,18 L8,12 L3,9 L10,10 Z",
  "stdbank": "M4,4 H20 V12 Q19,18 12,21 Q5,18 4,12 Z M7,12 L10,9 L16,10 L12,14 L17,13",
  "wechat": "M3,10 C3,4 14,3 16,9 C17,14 10,17 6,14 L3,16 L4,12 Z M10,15 Q11,20 17,18 L20,20 L19,17 Q23,13 19,10 M7,9 h.2 M11,9 h.2",
  "alipay": "M5,6 H16 M11,3 V8 M4,10 H15 C14,15 8,20 4,17 C1,13 8,12 13,15 L21,18",
  "quickpass": "M3,6 H14 L11,11 H16 L7,20 L9,14 H5 Z M17,6 Q21,8 21,12 M16,9 Q18,10 18,12",
  "paypal": "M5,20 L8,4 H15 C21,4 21,12 15,13 H10 L9,18 M13,9 H17 C22,10 19,17 15,17 H13 L12,21",
  "wise": "M3,6 H17 L12,10 H20 L9,20 L12,14 H5 L9,10 Z",
  "revolut": "M5,20 V5 H13 Q18,5 18,9 Q18,13 13,13 H9 M12,13 L19,20",
  "applepay": "M2,9 H16 V19 H2 Z M2,12 H16 M17,3 Q22,5 22,10 M17,6 Q19,7 19,10",
  "visa": "M2,8 L5,17 L10,7 M13,8 L11,17 M16,17 L20,8 L22,17 M17,14 H21",
  "mastercard": "M8,6 A6,6 0,1 0,8.01,6 M16,6 A6,6 0,1 0,16.01,6 M12,8 Q15,12 12,16",
  "unionpay": "M3,6 H9 L6,18 H1 Z M10,6 H16 L13,18 H7 Z M17,6 H23 L20,18 H14 Z",
  "jcb": "M3,5 H8 V17 L6,19 H3 Z M10,5 H15 V17 L13,19 H10 Z M17,5 H22 V17 L20,19 H17 Z",
  "passbook": "M3,5 Q8,4 12,7 Q16,4 21,5 V18 Q16,17 12,20 Q8,17 3,18 Z M12,7 V20 M5,9 L9,10 M15,10 L18,9",
  "cash": "M2,6 H22 V18 H2 Z M12,9 A3,3 0,1 0,12.01,9 M5,10 H6 M18,14 H19",
  "campus": "M2,10 L12,5 L22,10 L12,15 Z M6,13 V17 Q12,21 18,17 V13 M21,11 V16",
  "transit": "M5,5 Q5,3 8,3 H16 Q19,3 19,6 V16 H5 Z M7,7 H17 V11 H7 Z M8,16 L5,21 M16,16 L19,21 M9,19 H15",
  "gift": "M3,10 H21 V14 H3 Z M5,14 V20 H19 V14 M12,10 V20 M12,10 C3,10 6,1 10,6 Z M12,10 C20,10 19,2 15,6 Z",
  "reserve": "M4,6 H20 V20 H4 Z M3,4 H21 M8,10 H16 M12,13 V18 M9.5,15.5 H14.5",
  "wallet": "M3,8 L17,4 L19,9 M3,8 H21 V19 H3 Z M16,12 H21 V16 H16 Z",
  "savings": "M4,10 Q5,5 12,6 L17,3 L18,8 L21,10 V15 H18 L16,19 H14 V17 H9 V19 H6 L5,15 L3,14 Z M10,8 H13 M17,10 h.2",
  "credit": "M2,5 H22 V19 H2 Z M2,9 H22 M5,14 H10 M13,16 H17"
}
LETTERS = {
  "2": "M0,1 Q2,-1 4,1 Q5,3 2,5 L0,7 H4",
  "A": "M0,7 L2,0 L4,7 M.8,4.5 H3.2",
  "B": "M0,0 V7 H2 Q5,7 4,5 Q4,4 2,3.5 Q5,3 4,1 Q3,0 2,0 Z M0,3.5 H2",
  "C": "M4,1 Q3,0 2,0 Q0,0 0,3.5 Q0,7 2,7 Q3,7 4,6",
  "D": "M0,0 V7 H1 Q4,7 4,3.5 Q4,0 1,0 Z",
  "E": "M4,0 H0 V7 H4 M0,3.5 H3",
  "F": "M4,0 H0 V7 M0,3.5 H3",
  "G": "M4,1 Q3,0 2,0 Q0,0 0,3.5 Q0,7 2,7 H4 V4 H2",
  "H": "M0,0 V7 M4,0 V7 M0,3.5 H4",
  "I": "M0,0 H4 M2,0 V7 M0,7 H4",
  "J": "M4,0 V4.5 Q4,8 1,7 L0,6",
  "K": "M0,0 V7 M4,0 L0,4 L4,7",
  "L": "M0,0 V7 H4",
  "M": "M0,7 V0 L2,4 L4,0 V7",
  "N": "M0,7 V0 L4,7 V0",
  "O": "M2,0 Q0,0 0,3.5 Q0,7 2,7 Q4,7 4,3.5 Q4,0 2,0 Z",
  "P": "M0,7 V0 H2 Q4,0 4,2 Q4,4 2,4 H0",
  "Q": "M2,0 Q0,0 0,3.5 Q0,7 2,7 Q4,7 4,3.5 Q4,0 2,0 Z M2,5 L5,8",
  "R": "M0,7 V0 H2 Q4,0 4,2 Q4,4 2,4 H0 M2,4 L4,7",
  "S": "M4,1 Q2,-1 0,1 Q-1,3 2,3.5 Q5,4 4,6 Q2,8 0,6",
  "T": "M0,0 H4 M2,0 V7",
  "U": "M0,0 V5 Q0,7 2,7 Q4,7 4,5 V0",
  "V": "M0,0 L2,7 L4,0",
  "W": "M0,0 L.7,7 L2,4 L3.3,7 L4,0",
  "X": "M0,0 L4,7 M4,0 L0,7",
  "Y": "M0,0 L2,3 L4,0 M2,3 V7",
  "Z": "M0,0 H4 L0,7 H4"
}
ICONS = [["icbc","IC"],["abc","AB"],["boc","BO"],["ccb","CC"],["cmb","CM"],["bcm","BC"],["psbc","PS"],["citic","CT"],["ceb","CE"],["cmbc","MS"],["cib","CI"],["spdb","SP"],["pab","PA"],["hxb","HX"],["cgb","CG"],["bob","BJ"],["bos","SH"],["njcb","NJ"],["hzb","HZ"],["nbcb","NB"],["hsbc","HS"],["hsb","HG"],["bochk","BH"],["sc","SC"],["bea","EA"],["bocm","BM"],["esun","ES"],["ctbc","CB"],["cathay","CU"],["taishin","TS"],["chase","CH"],["citi","CTI"],["bofa","BA"],["wells","WF"],["capone","CO"],["usb","US"],["rbc","RB"],["td","TD"],["bmo","MO"],["scotia","SB"],["barclays","BL"],["lloyds","LL"],["natwest","NW"],["db","DB"],["commerz","CBK"],["santander","SA"],["bbva","BV"],["ing","IN"],["bnp","BN"],["sg","SG"],["ubs","UB"],["unicredit","UC"],["nordea","NO"],["mufg","MU"],["smbc","SM"],["mizuho","MZ"],["japanpost","JP"],["kb","KB"],["shinhan","SN"],["hana","HA"],["dbs","DS"],["ocbc","OC"],["uob","UO"],["maybank","MY"],["cimb","CI2"],["cba","AU"],["anz","AZ"],["sbi","SI"],["hdfc","HD"],["nubank","NU"],["itau","IT"],["qnb","QN"],["stdbank","ST"],["enbd","EN"],["wechat","WC"],["alipay","AL"],["quickpass","QP"],["paypal","PP"],["wise","WI"],["revolut","RV"],["applepay","AP"],["googlepay","GP"],["samsungpay","SS"],["paypay","PY"],["grabpay","GR"],["visa","VI"],["mastercard","MC"],["unionpay","UP"],["jcb","JC"],["amex","AX"],["discover","DI"],["passbook","book"],["cash","cash"],["campus","campus"],["transit","transit"],["gift","gift"],["reserve","reserve"],["wallet","wallet"],["savings","savings"],["debit","debit"],["other","other"],["credit","credit"]]
STROKE = 'android:fillColor="@android:color/transparent" android:strokeColor="#FFFFFFFF" android:strokeLineCap="round" android:strokeLineJoin="round"'
def path(data,width):
    return f'<path {STROKE} android:strokeWidth="{width}" android:pathData={quoteattr(data)}/>'
def render(key, monogram):
    if key in MOTIFS:
        inner = path(MOTIFS[key],1.65)
    else:
        # Original geometric letterforms; a compact institution code stays legible in small tiles.
        scale = min(1.80,18/(len(monogram)*5.8-1.8))
        left = (24-(len(monogram)*5.8-1.8)*scale)/2
        top = (24-7*scale)/2
        inner = ''
        for i,c in enumerate(monogram):
            inner += f'<group android:scaleX="{scale:.3f}" android:scaleY="{scale:.3f}" android:translateX="{left+i*5.8*scale:.3f}" android:translateY="{top:.3f}">{path(LETTERS[c],1.05)}</group>'
    return f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">{inner}</vector>\n'
if __name__ == "__main__":
    for key,mark in ICONS:
        (OUT/f"inst_{key}.xml").write_text(render(key,mark),encoding="utf-8")
    print(f"Rendered {len(ICONS)} local vector drawables.")
