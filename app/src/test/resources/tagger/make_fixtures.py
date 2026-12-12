#!/usr/bin/env python3
# Makes the fixtures for AlbumMatcherTest: per scenario, the AcoustID lookup
# answer for each file of a folder (same shape as /v2/lookup with
# meta=recordings+releases+releasegroups+tracks) and the MusicBrainz release
# answers (/ws/2/release/{mbid}?inc=recordings+artist-credits+release-groups).
# Made-up ids and titles. Run from this folder: python3 make_fixtures.py
# SPDX-License-Identifier: GPL-2.0-or-later
import json

def rel_ref(r, rec_pos):
    return {"id": r["id"], "title": r["title"], "country": r.get("country", ""),
            "date": {"year": r["year"]}, "track_count": len(r["tracks"]), "medium_count": 1,
            "releasegroup": {"id": r["rg"]},
            "mediums": [{"position": 1, "track_count": len(r["tracks"]), "format": "CD",
                         "tracks": [{"position": rec_pos, "title": r["tracks"][rec_pos - 1][1]}]}]}

def mb_release(r):
    return {"id": r["id"], "title": r["title"], "date": "%d-01-01" % r["year"], "country": r.get("country", ""),
            "text-representation": {"script": r.get("script", "Latn"), "language": r.get("lang", "eng")},
            "release-group": {"id": r["rg"]},
            "artist-credit": [{"name": r["artist"], "joinphrase": ""}],
            "media": [{"position": 1, "track-count": len(r["tracks"]),
                       "tracks": [{"position": i + 1, "number": str(i + 1), "title": t[1], "length": t[2] * 1000,
                                   "recording": {"id": t[0], "title": t[1]},
                                   "artist-credit": [{"name": r["artist"], "joinphrase": ""}]}
                                  for i, t in enumerate(r["tracks"])]}]}

def album(rid, rg, title, artist, year, country, recs, script="Latn", lang="eng"):
    return {"id": rid, "rg": rg, "title": title, "artist": artist, "year": year, "country": country,
            "script": script, "lang": lang, "tracks": recs}

def recs(prefix, n, names=None):
    return [("%s-rec-%02d" % (prefix, i), (names[i - 1] if names else "%s Song %d" % (prefix, i)), 180 + i * 7)
            for i in range(1, n + 1)]

def lookup(file_recs, releases, score=0.95):
    """file_recs: list of (rec id, title) the file matched"""
    results = []
    for rid, title in file_recs:
        rels = []
        for r in releases:
            for pos, t in enumerate(r["tracks"], 1):
                if t[0] == rid:
                    rels.append(rel_ref(r, pos))
        results.append({"id": "aid-" + rid, "score": score,
                        "recordings": [{"id": rid, "title": title, "duration": 0,
                                        "artists": [{"name": "Artist"}], "releases": rels}]})
    return {"status": "ok", "results": results}

def scenario(name, files, releases):
    out = {"folder": files, "releases": {r["id"]: mb_release(r) for r in releases}}
    with open(name + ".json", "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)

def files_for(tracks, releases, score=0.95, names=None, dur_shift=0):
    return [{"name": (names[i] if names else "track%02d.mp3" % (i + 1)), "duration": t[2] + dur_shift,
             "acoustid": lookup([(t[0], t[1])], releases, score)} for i, t in enumerate(tracks)]

# 1. 素直な1枚（ベスト盤に2曲だけ載っている）
a = recs("simple", 10)
A = album("rel-simple", "rg-simple", "Simple Album", "Simple Band", 2001, "GB", a)
best = album("rel-best", "rg-best", "Greatest Hits", "Various", 2010, "GB",
             [a[2], a[6]] + recs("other", 18))
scenario("simple", files_for(a, [A, best]), [A, best])

# 2. ベスト盤やコンピレーションに散らばる（どの曲も2〜3枚のコンピに載っている）
s = recs("scatter", 12)
S = album("rel-scatter", "rg-scatter", "Scatter Album", "Scatter", 1999, "US", s)
comps = [album("rel-comp%d" % k, "rg-comp%d" % k, "Hits %d" % k, "Various", 2000 + k, "US",
               [s[(k * 3 + j) % 12] for j in range(3)] + recs("c%d" % k, 17)) for k in range(6)]
scenario("scatter", files_for(s, [S] + comps), [S] + comps)

# 3. 日本盤と海外盤（同じアルバム・同じ曲数）
j = recs("jp", 11, ["朝のうた", "坂道", "いつもの道", "夕焼けまで", "雨", "星", "夜", "風", "海", "空", "おわり"])
JP = album("rel-jp-jp", "rg-jp", "はじまりの朝", "あおぞらバンド", 2005, "JP", j, "Jpan", "jpn")
US = album("rel-jp-us", "rg-jp", "Hajimari no Asa", "Aozora Band", 2004, "US", j, "Latn", "eng")
scenario("jp_vs_overseas", files_for(j, [US, JP]), [US, JP])

# 4. 曲数の違う盤（日本盤はボーナス2曲で12曲、海外盤は10曲）。フォルダは10曲と12曲の2通り
b = recs("bonus", 12)
B_JP = album("rel-bonus-jp", "rg-bonus", "Bonus Album", "Bonus", 2006, "JP", b, "Jpan", "jpn")
B_US = album("rel-bonus-us", "rg-bonus", "Bonus Album", "Bonus", 2006, "US", b[:10])
scenario("count_10", files_for(b[:10], [B_JP, B_US]), [B_JP, B_US])
scenario("count_12", files_for(b, [B_JP, B_US]), [B_JP, B_US])

# 5. 1曲も合わない
scenario("none", [{"name": "track%02d.mp3" % i, "duration": 200, "acoustid": {"status": "ok", "results": []}}
                  for i in range(1, 9)], [])

# 6. 同じ曲番号に2つ当たる（3曲目のファイルが2つ）、一致度の低い行、長さの合わない行
d = recs("dup", 8)
D = album("rel-dup", "rg-dup", "Dup Album", "Dup", 2003, "DE", d)
fs = files_for(d, [D])
fs.append({"name": "track03 (copy).mp3", "duration": d[2][2], "acoustid": lookup([(d[2][0], d[2][1])], [D])})
fs[4]["acoustid"] = lookup([(d[4][0], d[4][1])], [D], score=0.6)   # 一致度が低い
fs[5]["duration"] += 30                                          # 長さが合わない
scenario("duplicate", fs, [D])

# 7. 2つの別のアルバムが同じくらい合う（選んでもらう）
x = recs("x", 6)
X1 = album("rel-x1", "rg-x1", "Live", "X", 2001, "GB", x)
X2 = album("rel-x2", "rg-x2", "Studio", "X", 2000, "GB", x)
scenario("close", files_for(x, [X1, X2]), [X1, X2])
