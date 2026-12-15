"""#678 helpers. Usage:
  collectionquery.py pick DB [ID]          -> index|id|name|packages|gamekeys for the first usable collection
  collectionquery.py marked DB ID          -> each member marked shown when hidden, one per line
  collectionquery.py hide-apps PKGS PAGES  < prefs xml  -> prefs xml with PKGS (comma list) in hidden_apps_0..PAGES-1
  collectionquery.py hide-games KEYS       < prefs xml  -> prefs xml with KEYS (| list) added to hidden_games
  collectionquery.py has-apps PKGS         < prefs xml  -> exit 0 when every page 0 hides every package
  collectionquery.py has-games KEYS        < prefs xml  -> exit 0 when hidden_games holds every key
A usable collection holds at least one member that is listed today: an installed app (checked by
the caller) or a game in the library. One with a member already marked shown when hidden is skipped. Game keys are the hide keys: system/absolute-or-relative path.
"""
import json
import sqlite3
import sys
import xml.etree.ElementTree as ET

APP = "@app"


def pick(db, wanted):
    con = sqlite3.connect(db)
    rows = con.execute("SELECT id, name FROM collections ORDER BY position, name COLLATE NOCASE").fetchall()
    for index, (cid, name) in enumerate(rows):
        if wanted and str(cid) != wanted:
            continue
        if con.execute(
                "SELECT COUNT(*) FROM collection_games WHERE collectionId = ? AND shownWhenHidden = 1", (cid,)).fetchone()[0]:
            continue
        apps = [r[0] for r in con.execute(
            "SELECT relativePath FROM collection_games WHERE collectionId = ? AND systemId = ?", (cid, APP))]
        games = [f"{s}/{a or r}" for s, r, a in con.execute(
            "SELECT g.systemId, g.relativePath, g.absolutePath FROM collection_games cg "
            "JOIN games g ON g.systemId = cg.systemId AND g.relativePath = cg.relativePath "
            "WHERE cg.collectionId = ? AND g.isHidden = 0 GROUP BY g.systemId, g.relativePath", (cid,))]
        if apps or games:
            print(f"{index}|{cid}|{name}|{','.join(sorted(set(apps)))}|{'|'.join(sorted(set(games)))}")
            return 0
    return 1


def marked(db, cid):
    con = sqlite3.connect(db)
    for system, path in con.execute(
            "SELECT systemId, relativePath FROM collection_games WHERE collectionId = ? AND shownWhenHidden = 1", (cid,)):
        print(f"{system}/{path}")
    return 0


def read_prefs():
    raw = sys.stdin.read()
    try:
        return ET.fromstring(raw) if raw.strip() else ET.Element("map")
    except ET.ParseError:
        return ET.Element("map")


def node(root, key):
    found = next((item for item in root if item.get("name") == key), None)
    return found if found is not None else ET.SubElement(root, "string", name=key)


def dump(root):
    print("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>")
    print(ET.tostring(root, encoding="unicode"))
    return 0


def hide_apps(packages, pages):
    root = read_prefs()
    for page in range(pages):
        item = node(root, f"hidden_apps_{page}")
        current = [p for p in (item.text or "").split(",") if p]
        item.text = ",".join(current + [p for p in packages if p not in current])
    return dump(root)


def games_in(root):
    item = next((i for i in root if i.get("name") == "hidden_games"), None)
    try:
        return list(json.loads(item.text or "[]")) if item is not None else []
    except ValueError:
        return []


def hide_games(keys):
    root = read_prefs()
    current = games_in(root)
    node(root, "hidden_games").text = json.dumps(current + [k for k in keys if k not in current])
    return dump(root)


def main(argv):
    command, args = argv[1], argv[2:]
    split = lambda text, sep: [p for p in text.split(sep) if p]
    if command == "pick":
        return pick(args[0], args[1] if len(args) > 1 else "")
    if command == "marked":
        return marked(args[0], args[1])
    if command == "hide-apps":
        return hide_apps(split(args[0], ","), int(args[1]))
    if command == "hide-games":
        return hide_games(split(args[0], "|"))
    if command == "has-apps":
        root = read_prefs()
        page = next((i for i in root if i.get("name") == "hidden_apps_0"), None)
        held = set((page.text or "").split(",")) if page is not None else set()
        return 0 if set(split(args[0], ",")) <= held else 1
    if command == "has-games":
        return 0 if set(split(args[0], "|")) <= set(games_in(read_prefs())) else 1
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
