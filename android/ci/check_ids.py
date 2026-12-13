"""Сравнивает номера ресурсов в собранном APK с закреплёнными (app/stable-ids.txt).

Изменился номер старого ресурса — ошибка: после обновления виджет может не загрузиться.
Появились новые ресурсы — предупреждение: их стоит дописать в stable-ids.txt.
"""
import sys


def load(path):
    out = {}
    for line in open(path, encoding="utf-8"):
        line = line.strip()
        if " = " not in line:
            continue
        name, rid = line.split(" = ", 1)
        out[name.strip()] = rid.strip().lower()
    return out


stable = load(sys.argv[1])
now = load(sys.argv[2])
changed = [f"{n}: было {stable[n]}, стало {now[n]}" for n in sorted(now) if n in stable and stable[n] != now[n]]
new = [f"{n} = {now[n]}" for n in sorted(now) if n not in stable]
same = sum(1 for n in now if stable.get(n) == now[n])
print(f"Ресурсов в APK: {len(now)}; номер совпадает: {same}; новых: {len(new)}; изменилось: {len(changed)}")
for line in new:
    print(f"::warning::Новый ресурс — допиши в android/app/stable-ids.txt: {line}")
if changed:
    for line in changed:
        print(f"::error::Сдвинулся номер ресурса {line}")
    sys.exit(1)
