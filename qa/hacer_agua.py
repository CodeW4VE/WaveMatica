"""Arma schems/agua.litematic para el guion `agua` (pip install litemapy). Una fila en x, z=0:
x0 losa con agua, x2 losa seca, x4 losa con agua (en el mundo ya mojada), x6 fuente de agua, x8 aire.
El mundo lo arma el driver."""
from pathlib import Path
from litemapy import BlockState, Region

r = Region(0, 0, 0, 9, 1, 1)
r[0, 0, 0] = BlockState("minecraft:oak_slab", type="bottom", waterlogged="true")
r[2, 0, 0] = BlockState("minecraft:oak_slab", type="bottom", waterlogged="false")
r[4, 0, 0] = BlockState("minecraft:oak_slab", type="bottom", waterlogged="true")
r[6, 0, 0] = BlockState("minecraft:water", level="0")
s = r.as_schematic(name="agua", author="banco", description="WaveMatica 1.4: cubo de agua con Easy Place")
out = Path(__file__).parent / "schems" / "agua.litematic"
s.save(str(out))
print(out)
