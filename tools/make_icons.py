"""Converts Material icon SVGs (npm @material-design-icons/svg, Round = filled with rounded corners, the style every app uses since 2026-12-13) into Android vector drawables.

    npm pack @material-design-icons/svg && tar xzf material-design-icons-svg-*.tgz
    python3 -I tools/make_icons.py package/round app/src/main/res/drawable NAME [NAME ...]

Each NAME becomes res/drawable/ic_NAME.xml. Only <path d> and <circle> elements are used, which is all these icons have.
"""
import re
import sys

src, dst, names = sys.argv[1], sys.argv[2], sys.argv[3:]
for name in names:
    svg = open(f"{src}/{name}.svg", encoding="utf-8").read()
    paths = re.findall(r'<path[^>]*?\sd="([^"]+)"', svg)
    for cx, cy, r in re.findall(r'<circle[^>]*cx="([\d.]+)"[^>]*cy="([\d.]+)"[^>]*r="([\d.]+)"', svg):
        cx, cy, r = float(cx), float(cy), float(r)
        paths.append(f"M{cx - r},{cy}a{r},{r} 0 1,0 {2 * r},0a{r},{r} 0 1,0 {-2 * r},0")
    if not paths:
        sys.exit(f"{name}: no paths")
    body = "".join(f'\n    <path\n        android:fillColor="#FF000000"\n        android:pathData="{d}" />' for d in paths)
    with open(f"{dst}/ic_{name}.xml", "w", encoding="utf-8") as f:
        f.write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Material icon "{name}" (round) by Google, Apache License 2.0. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">{body}
</vector>
''')
    print("ic_" + name)
