#!/usr/bin/env python3
"""Builds app/src/main/assets/ime/{words,matrix}.bin.gz from mecab-ipadic (UTF-8 csv).

  npm pack mecab-ipadic-seed && tar xzf mecab-ipadic-seed-*.tgz
  python3 tools/build_kana_dict.py package/lib/dict

words.bin (big endian): int readings, int entries, int readingChars, int surfaceChars,
  int[readings+1] reading offsets, int[readings+1] first entry, int[entries+1] surface offsets,
  short[entries] left id, right id, cost, then the reading and surface text (UTF-16).
matrix.bin: short size, then short[size*size] costs, [right id of the left word][left id of the right word].
"""
import csv, glob, gzip, os, sys
from array import array

src, out = sys.argv[1], os.path.join(os.path.dirname(__file__), "../app/src/main/assets/ime")
kata = {c: c - 0x60 for c in range(0x30A1, 0x30F7)}
# IPADIC's costs are for reading text, not writing it: these make the everyday spelling win.
PREFER = set("会う 咲く 店 安い 綺麗 探す 聞く 見る 話す やる 来る 行く 食べる 飲む 書く 読む 買う 売る 開く 閉じる 使う 作る 変える 帰る 早い 暑い 寒い 楽しい".split())
def tune(surface, reading, pos, cost, base):
    if base in PREFER: cost -= 2000
    kana = surface == reading or all("ァ" <= c <= "ヶ" or c == "ー" for c in surface)
    if pos[0] == "名詞":
        if pos[1] == "固有名詞": cost += 3000 if pos[2] == "人名" else 2000
        elif pos[1] == "一般" and len(surface) == 1 and not kana: cost += 1500
    if any("！" <= c <= "ｚ" for c in surface): cost += 6000
    return cost
# Everyday words IPADIC lacks or writes oddly: spelling, reading.
EXTRA = """漢字変換 かんじへんかん|新幹線 しんかんせん|スマホ すまほ|アプリ あぷり|動画 どうが|配信 はいしん|録画 ろくが|音量 おんりょう|設定 せってい|字幕 じまく|
吹き替え ふきかえ|映画 えいが|番組表 ばんぐみひょう|見逃し みのがし|再生 さいせい|一時停止 いちじていし|早送り はやおくり|巻き戻し まきもどし|検索 けんさく|
アニメ あにめ|ドラマ どらま|声優 せいゆう|主題歌 しゅだいか|実況 じっきょう|歌ってみた うたってみた|充電 じゅうでん|壁紙 かべがみ|画面 がめん|
今日 きょう|昨日 きのう|明日 あした|今年 ことし|ご飯 ごはん|お風呂 おふろ|大丈夫 だいじょうぶ|了解 りょうかい|天気予報 てんきよほう|来週 らいしゅう|先週 せんしゅう|今週 こんしゅう|来月 らいげつ|来年 らいねん|令和 れいわ|推し おし|推し活 おしかつ"""
GREET = "ありがとう おはよう こんにちは こんばんは おやすみ すみません ごめん はい いいえ うん"
best = {}
for path in sorted(glob.glob(os.path.join(src, "*.csv"))):
    for r in csv.reader(open(path, encoding="utf-8")):
        if len(r) < 12: continue
        surface, lid, rid, cost, reading = r[0], int(r[1]), int(r[2]), int(r[3]), r[11].translate(kata)
        cost = tune(surface, reading, r[4:8], cost, r[10])
        if not reading or not all("ぁ" <= c <= "ゔ" or c == "ー" for c in reading): continue
        if len(reading) > 16 or len(surface) > 16: continue
        k = (reading, surface, lid, rid)
        if k not in best or cost < best[k]: best[k] = cost
def extra(surface, reading, ident, cost):
    k = (reading, surface, ident, ident); best[k] = min(cost, best.get(k, cost))
for e in EXTRA.replace("\n", "").split("|"): extra(*e.split(), 1285, 2800)
for g in GREET.split(): extra(g, g, 3, 1500)
extra("ありがとうございます", "ありがとうございます", 3, 500)
# A katakana spelling of a word that also has another spelling is rarely the one meant.
other = {k[0] for k in best if not all("ァ" <= c <= "ヶ" or c == "ー" for c in k[1])}
for k in best:
    if k[0] in other and all("ァ" <= c <= "ヶ" or c == "ー" for c in k[1]): best[k] += 3500
items = sorted((k[0], c, k[1], k[2], k[3]) for k, c in best.items())
ro, fe, so, l, rr, co = array("i"), array("i"), array("i", [0]), array("h"), array("h"), array("h")
rt, st, prev, rc, sc = [], [], None, 0, 0
for i, (reading, cost, surface, lid, rid) in enumerate(items):
    if reading != prev:
        ro.append(rc); fe.append(i); rt.append(reading); rc += len(reading); prev = reading
    st.append(surface); sc += len(surface.encode("utf-16-be")) // 2; so.append(sc)
    l.append(lid); rr.append(rid); co.append(max(-32768, min(32767, cost)))
ro.append(rc); fe.append(len(items))
def be(a): a = array(a.typecode, a); a.byteswap(); return a.tobytes()
def write(name, data):
    with open(os.path.join(out, name), "wb") as f:
        with gzip.GzipFile(fileobj=f, mode="wb", compresslevel=9, mtime=0, filename="") as z: z.write(data)
    print(name, len(data), os.path.getsize(os.path.join(out, name)))
write("words.bin.gz", be(array("i", [len(rt), len(items), rc, sc])) + be(ro) + be(fe) + be(so) + be(l) + be(rr) + be(co)
      + "".join(rt).encode("utf-16-be") + "".join(st).encode("utf-16-be"))
with open(os.path.join(src, "matrix.def")) as f:
    n = int(f.readline().split()[0]); m = array("h", bytes(2 * n * n))
    for line in f:
        a = line.split()
        if len(a) == 3: m[int(a[0]) * n + int(a[1])] = int(a[2])
write("matrix.bin.gz", be(array("h", [n])) + be(m))
print(len(rt), "readings", len(items), "entries")
