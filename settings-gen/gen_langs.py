# Per-language assets: what each of Rockbox's languages changes from English.
#
# For every .lng Rockbox built, settings_dump runs with it loaded (Rockbox's
# own lang_core_load()), and this keeps the strings and the settings' value
# labels that differ from English:
#   langs/<file>.json  {"rtl": 0|1, "strings": {LANG_*: text}, "labels": {index: [[value, text]...]}}
#   langs/index.json   [{"file", "locale", "name"}], Rockbox Utility's language table
#                      (utils/rbutilqt/rbutil.ini [languages]) for the languages there are files for.
#
# SPDX-License-Identifier: GPL-2.0-or-later
import json, os, re, subprocess, sys

exe, lngdir, english_json, rb, outdir = sys.argv[1:6]
en = json.load(open(english_json))
names = en["lang_names"]
en_labels = {s["index"]: s.get("labels") for s in en["settings"]}
os.makedirs(outdir, exist_ok=True)

files = sorted(f[:-4] for f in os.listdir(lngdir) if f.endswith(".lng"))
for f in files:
    raw = subprocess.run([exe, os.path.join(lngdir, f + ".lng")], capture_output=True, text=True, check=True).stdout
    raw = re.sub(r'"@0x[0-9a-f]+"', "null", raw.replace('"@(nil)"', "null"))
    d = json.loads(raw)
    strings = {names[i]: t for i, t in enumerate(d["lang_strings"])
               if i < len(names) and t and t != en["lang"].get(names[i])}
    labels = {str(s["index"]): s["labels"] for s in d["settings"]
              if s.get("labels") and s["labels"] != en_labels.get(s["index"])}
    with open(os.path.join(outdir, f + ".json"), "w") as o:
        json.dump({"rtl": d["rtl"], "strings": strings, "labels": labels}, o, ensure_ascii=False, separators=(",", ":"))

# Rockbox Utility's table: locale=file,native name.
index, inlangs = [], False
for line in open(os.path.join(rb, "utils/rbutilqt/rbutil.ini"), encoding="utf-8"):
    line = line.strip()
    if line.startswith("["):
        inlangs = line == "[languages]"
        continue
    m = re.match(r"([A-Za-z_]+)=([^,]+),(.+)", line) if inlangs else None
    if not m:
        continue
    locale, f, name = m.groups()
    # rbutil.ini's names for two files that are named differently in apps/lang.
    f = {"ukranian": "ukrainian", "moldavian": "moldoveneste"}.get(f, f)
    if f in files:
        index.append({"file": f, "locale": locale, "name": name})
listed = {e["file"] for e in index}
for f in files:
    if f not in listed:
        index.append({"file": f, "locale": "", "name": f})
with open(os.path.join(outdir, "index.json"), "w") as o:
    json.dump(index, o, ensure_ascii=False, indent=0)
print(f"{len(files)} languages -> {outdir}")
