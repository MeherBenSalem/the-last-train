"""Writes NBT. Python int is Int, float is Double, bool is Byte; b(), s(), l(), f() give the other number types; numpy arrays become NBT arrays."""
import gzip
import struct

import numpy as np


class b(int): pass
class s(int): pass
class l(int): pass
class f(float): pass


def _str(t):
    e = t.encode("utf-8")
    return struct.pack(">H", len(e)) + e


def _kind(v):
    if isinstance(v, (bool, b)): return 1
    if isinstance(v, s): return 2
    if isinstance(v, l): return 4
    if isinstance(v, (int, np.integer)): return 3
    if isinstance(v, f): return 5
    if isinstance(v, (float, np.floating)): return 6
    if isinstance(v, str): return 8
    if isinstance(v, (list, tuple)): return 9
    if isinstance(v, dict): return 10
    if isinstance(v, bytes): return 10  # a compound that is already encoded
    if isinstance(v, np.ndarray): return {"i1": 7, "u1": 7, "i4": 11, "i8": 12}[v.dtype.str[1:]]
    raise TypeError(type(v))


def _payload(v, k):
    if k == 1: return struct.pack(">b", v)
    if k == 2: return struct.pack(">h", v)
    if k == 3: return struct.pack(">i", v)
    if k == 4: return struct.pack(">q", v)
    if k == 5: return struct.pack(">f", v)
    if k == 6: return struct.pack(">d", v)
    if k == 8: return _str(v)
    if k == 9:
        kind = _kind(v[0]) if len(v) else 0
        return struct.pack(">bi", kind, len(v)) + b"".join(_payload(x, kind) for x in v)
    if k == 10:
        return v if isinstance(v, bytes) else compound(v)
    return struct.pack(">i", len(v)) + v.astype({7: "i1", 11: ">i4", 12: ">i8"}[k]).tobytes()


def compound(d):
    return b"".join(bytes([k := _kind(v)]) + _str(n) + _payload(v, k) for n, v in d.items()) + b"\0"


def root(d):
    return b"\x0a\0\0" + compound(d)


def save(d, path):
    with open(path, "wb") as out:
        out.write(gzip.compress(root(d), 6, mtime=0))


def load(data):
    """Reads NBT bytes into plain Python values (for checks)."""
    if data[:2] == b"\x1f\x8b":
        data = gzip.decompress(data)
    pos = 0

    def take(fmt):
        nonlocal pos
        r = struct.unpack_from(">" + fmt, data, pos)[0]
        pos += struct.calcsize(fmt)
        return r

    def text():
        nonlocal pos
        n = take("H")
        pos += n
        return data[pos - n:pos].decode("utf-8", "replace")

    def value(k):
        nonlocal pos
        if k in (1, 2, 3, 4, 5, 6): return take("_bhiqfd"[k])
        if k == 8: return text()
        if k in (7, 11, 12):
            n, t = take("i"), {7: ">i1", 11: ">i4", 12: ">i8"}[k]
            r = np.frombuffer(data, t, n, pos)
            pos += r.nbytes
            return r
        if k == 9:
            kind, n = take("b"), take("i")
            return [value(kind) for _ in range(n)]
        out = {}
        while (kind := take("b")):
            name = text()
            out[name] = value(kind)
        return out
    pos = 3 + struct.unpack_from(">H", data, 1)[0]
    return value(10)
