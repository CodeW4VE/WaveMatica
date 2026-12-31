#!/usr/bin/env python3
"""retardo.py <puerto> <puerto del server> <ms>: proxy TCP con latencia. En local el server contesta tan rápido que
Litematica carga sus placements DESPUÉS del saludo de Syncmatica; con ping real es al revés, y es otro camino del código."""
import asyncio
import sys

PORT, TARGET, DELAY = int(sys.argv[1]), int(sys.argv[2]), int(sys.argv[3]) / 1000


async def pipe(r, w):
    loop, q = asyncio.get_running_loop(), asyncio.Queue()

    async def send():
        while True:
            at, data = await q.get()
            await asyncio.sleep(max(0, at - loop.time()))
            if not data:
                w.close()
                return
            w.write(data)
            await w.drain()

    t = asyncio.create_task(send())
    try:
        while data := await r.read(65536):
            q.put_nowait((loop.time() + DELAY, data))
    except ConnectionError:
        pass
    q.put_nowait((loop.time() + DELAY, b''))
    await asyncio.gather(t, return_exceptions=True)


async def client(r, w):
    sr, sw = await asyncio.open_connection('127.0.0.1', TARGET)
    await asyncio.gather(pipe(r, sw), pipe(sr, w))


async def main():
    async with await asyncio.start_server(client, '127.0.0.1', PORT) as s:
        await s.serve_forever()

asyncio.run(main())
