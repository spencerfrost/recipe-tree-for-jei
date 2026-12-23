#!/usr/bin/env python3
"""Check that every JEI class/method/field the mod's bytecode references exists in a JEI jar.

The mod compiles against the newest 1.18.2 JEI API but must also run on JEI 10.2.x.
References that only exist in newer JEI are allowed only in the classes listed in
GUARDED (code that runs after a JeiCompat capability check).

    scripts/check-jei-compat.py build/classes/java/main path/to/jei-10.2.jar [more jars...]

Exit code 1 if any unguarded reference is missing from any jar.
"""
import struct
import sys
import zipfile
from pathlib import Path

# Classes allowed to use API newer than 10.2 (only reached after a JeiCompat check).
GUARDED = {
    "dev/pretzel/jeitree/gui/ModernButtons": "only loaded when JeiCompat.BUTTON_API",
    "dev/pretzel/jeitree/jei/JeiCompat": "getRecipeSlotsView only when JeiCompat.SLOTS_VIEW",
    "dev/pretzel/jeitree/jei/ModernBookmarks": "only called when JeiCompat.BOOKMARK_API",
}


def parse_class(data):
    """Return (name, super, interfaces, methods{(n,d)}, fields{(n,d)}, refs[(kind, owner, name, desc)])."""
    pos = 10
    count = struct.unpack(">H", data[8:10])[0]
    cp = [None] * count
    i = 1
    while i < count:
        tag = data[pos]
        if tag == 1:
            ln = struct.unpack(">H", data[pos + 1:pos + 3])[0]
            cp[i] = ("utf8", data[pos + 3:pos + 3 + ln].decode("utf-8", "replace"))
            pos += 3 + ln
        elif tag in (3, 4):
            pos += 5
        elif tag in (5, 6):
            pos += 9
            i += 1
        elif tag == 7:
            cp[i] = ("class", struct.unpack(">H", data[pos + 1:pos + 3])[0])
            pos += 3
        elif tag in (8, 16, 19, 20):
            pos += 3
        elif tag in (9, 10, 11):
            a, b = struct.unpack(">HH", data[pos + 1:pos + 5])
            cp[i] = ({9: "field", 10: "method", 11: "imethod"}[tag], a, b)
            pos += 5
        elif tag == 12:
            a, b = struct.unpack(">HH", data[pos + 1:pos + 5])
            cp[i] = ("nat", a, b)
            pos += 5
        elif tag == 15:
            pos += 4
        elif tag in (17, 18):
            pos += 5
        else:
            raise ValueError(f"bad constant pool tag {tag}")
        i += 1

    def utf(idx):
        return cp[idx][1]

    def cls(idx):
        return utf(cp[idx][1])

    _, this_i, super_i = struct.unpack(">HHH", data[pos:pos + 6])
    pos += 6
    n_if = struct.unpack(">H", data[pos:pos + 2])[0]
    pos += 2
    interfaces = [cls(struct.unpack(">H", data[pos + 2 * k:pos + 2 * k + 2])[0]) for k in range(n_if)]
    pos += 2 * n_if

    def members(pos):
        n = struct.unpack(">H", data[pos:pos + 2])[0]
        pos += 2
        out = set()
        for _ in range(n):
            _, ni, di, ac = struct.unpack(">HHHH", data[pos:pos + 8])
            pos += 8
            out.add((utf(ni), utf(di)))
            for _ in range(ac):
                ln = struct.unpack(">I", data[pos + 2:pos + 6])[0]
                pos += 6 + ln
        return out, pos

    fields, pos = members(pos)
    methods, pos = members(pos)

    refs = []
    for e in cp:
        if e and e[0] in ("field", "method", "imethod"):
            owner = cls(e[1])
            nat = cp[e[2]]
            refs.append((e[0], owner, utf(nat[1]), utf(nat[2])))
        elif e and e[0] == "class":
            refs.append(("class", utf(e[1]), None, None))
    name = cls(this_i)
    sup = cls(super_i) if super_i else None
    return name, sup, interfaces, methods, fields, refs


def load_jar(path):
    classes = {}
    with zipfile.ZipFile(path) as z:
        for n in z.namelist():
            if n.startswith("mezz/jei/") and n.endswith(".class"):
                name, sup, ifs, methods, fields, _ = parse_class(z.read(n))
                classes[name] = (sup, ifs, methods, fields)
    return classes


# Members JEI classes inherit from java.lang.Object / java.lang.Enum.
JAVA_LANG = {"java/lang/Object": {"equals", "hashCode", "toString", "getClass"},
             "java/lang/Enum": {"ordinal", "name", "compareTo", "getDeclaringClass", "equals", "hashCode", "toString"}}


def has_member(classes, owner, kind, name, desc, seen=None):
    """Look up a member in owner and its JEI supertypes. Non-JEI supertypes are assumed fine."""
    seen = seen or set()
    if owner in seen:
        return False
    seen.add(owner)
    c = classes.get(owner)
    if c is None:
        # A non-JEI owner (Object, Minecraft) is assumed fine only when it's the class we were
        # asked about, never as a parent: JEI members can't come from there.
        if len(seen) == 1 and not owner.startswith("mezz/jei/"):
            return True
        return kind != "field" and name in JAVA_LANG.get(owner, ())
    sup, ifs, methods, fields = c
    table = fields if kind == "field" else methods
    if (name, desc) in table:
        return True
    for parent in ([sup] if sup else []) + ifs:
        if parent and has_member(classes, parent, kind, name, desc, seen):
            return True
    return False


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    root = Path(sys.argv[1])
    mod_refs = []
    for f in root.rglob("*.class"):
        name, _, _, _, _, refs = parse_class(f.read_bytes())
        for r in refs:
            if r[1].startswith("mezz/jei/") or r[1].startswith("[Lmezz/jei/"):
                mod_refs.append((name.split("$")[0], name, r))

    failed = False
    for jar in sys.argv[2:]:
        classes = load_jar(jar)
        missing = {}
        for top, _, (kind, owner, mname, desc) in mod_refs:
            owner = owner.lstrip("[").removeprefix("L").removesuffix(";")
            ok = owner in classes if kind == "class" else has_member(classes, owner, kind, mname, desc)
            if not ok:
                key = (kind, owner, mname, desc)
                missing.setdefault(key, set()).add(top)
        unguarded = {k: v for k, v in missing.items() if not v <= GUARDED.keys()}
        print(f"{Path(jar).name}: {len(set(r for _, _, r in mod_refs))} JEI references, "
              f"{len(missing)} missing ({len(missing) - len(unguarded)} in guarded code)")
        for (kind, owner, mname, desc), users in sorted(missing.items()):
            tag = "guarded" if users <= GUARDED.keys() else "UNGUARDED"
            what = owner if kind == "class" else f"{owner}.{mname}{desc}"
            print(f"  [{tag}] {kind} {what}  <- {', '.join(sorted(u.split('/')[-1] for u in users))}")
        failed |= bool(unguarded)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
