#!/usr/bin/env python3
"""Publica un WaveMatica en mine.w4ve.xyz/dl y su manifiesto (lo que lee el aviso de versión del cliente).

Corre EN el Hetzner:  python3 publicar.py <jar> <release.json>
release.json: {"version": "1.3.0", "sha256": "...", "minimum": "1.0.0",
               "summary_es": "...", "summary_en": "...", "legacy": []}

- Aborta si el sha del jar no es el del release.json.
- Respalda el manifiesto y los jars que pisa en /root/wavematica-dl-backups/<fecha>/.
- El jar queda como wavematica-<version>-1.21.jar; "legacy" son nombres viejos que la gente tiene en
  links y que pasan a servir este mismo jar (así también les llega el aviso de las siguientes).
- Claves 1.21 y 1.21.1: es el mismo jar.
- Cada versión tiene que mover un número (el cliente ignora lo de después de '-' al comparar).
"""
import hashlib
import json
import os
import shutil
import sys
import time

DL = '/usr/share/nginx/minewave/dl'
BASE = 'https://mine.w4ve.xyz/dl/'
MANIFEST = os.path.join(DL, 'wavematica-latest.json')


def sha256(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def main():
    jar, rel_path = sys.argv[1], sys.argv[2]
    rel = json.load(open(rel_path, encoding='utf-8'))
    version = rel['version']
    got = sha256(jar)
    if got != rel['sha256']:
        sys.exit(f'sha del jar {got} != {rel["sha256"]}: no publico nada')
    name = f'wavematica-{version}-1.21.jar'
    backup = f'/root/wavematica-dl-backups/{time.strftime("%Y%m%d-%H%M%S")}'
    os.makedirs(backup)
    for f in [MANIFEST, os.path.join(DL, name)] + [os.path.join(DL, n) for n in rel.get('legacy', [])]:
        if os.path.exists(f):
            shutil.copy2(f, backup)
    if os.path.exists(MANIFEST):
        old = json.load(open(MANIFEST, encoding='utf-8'))
        print('manifiesto anterior:', {k: v.get('version') for k, v in old.items()})
    for target in [name] + rel.get('legacy', []):
        tmp = os.path.join(DL, target + '.tmp')
        shutil.copyfile(jar, tmp)
        os.chmod(tmp, 0o644)
        os.replace(tmp, os.path.join(DL, target))
    entry = {
        'version': version,
        'url': BASE + name,
        'sha256': got,
        'minimum': rel.get('minimum', '1.0.0'),
        'summary_es': rel.get('summary_es', ''),
        'summary_en': rel.get('summary_en', ''),
    }
    manifest = {'1.21': entry, '1.21.1': entry}
    tmp = MANIFEST + '.tmp'
    with open(tmp, 'w', encoding='utf-8') as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
        f.write('\n')
    os.chmod(tmp, 0o644)
    os.replace(tmp, MANIFEST)
    print('publicado', name, got[:16], 'respaldo en', backup)
    print('manifiesto sha', sha256(MANIFEST)[:16])


if __name__ == '__main__':
    main()
