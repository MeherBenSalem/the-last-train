"""TCP proxy that delays traffic in both directions, with jitter. usage: lag_proxy.py LISTEN TARGET ROUND_TRIP_MS"""
import asyncio
import random
import sys


async def pipe(reader, writer, delay):
    queue = asyncio.Queue()

    async def send():
        while True:
            due, data = await queue.get()
            if data is None:
                writer.close()
                return
            await asyncio.sleep(max(0, due - loop.time()))
            writer.write(data)
            await writer.drain()

    loop = asyncio.get_running_loop()
    task = asyncio.create_task(send())
    try:
        while data := await reader.read(65536):
            await queue.put((loop.time() + delay * random.uniform(0.8, 1.3), data))
    except ConnectionError:
        pass
    await queue.put((0, None))
    await task


async def main(listen, target, rtt):
    async def client(r, w):
        sr, sw = await asyncio.open_connection("127.0.0.1", target)
        await asyncio.gather(pipe(r, sw, rtt / 2000), pipe(sr, w, rtt / 2000), return_exceptions=True)

    server = await asyncio.start_server(client, "127.0.0.1", listen)
    async with server:
        await server.serve_forever()


asyncio.run(main(int(sys.argv[1]), int(sys.argv[2]), float(sys.argv[3])))
