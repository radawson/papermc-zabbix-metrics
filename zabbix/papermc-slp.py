#!/usr/bin/env python3
"""Minecraft Server List Ping. Prints one JSON object and always exits 0."""

from __future__ import annotations

import json
import socket
import struct
import sys
import time

DEFAULT_HOST = "127.0.0.1"
DEFAULT_PORT = 25565
TIMEOUT_SECONDS = 2.0
MAX_PACKET_BYTES = 1_048_576


def write_varint(value: int) -> bytes:
    value &= 0xFFFFFFFF
    out = bytearray()
    while True:
        byte = value & 0x7F
        value >>= 7
        if value:
            byte |= 0x80
        out.append(byte)
        if not value:
            break
    return bytes(out)


def read_exact(sock: socket.socket, size: int) -> bytes:
    buf = bytearray()
    while len(buf) < size:
        chunk = sock.recv(size - len(buf))
        if not chunk:
            raise EOFError("connection closed")
        buf += chunk
    return bytes(buf)


def read_varint(sock: socket.socket) -> int:
    number = 0
    for shift in range(0, 35, 7):
        byte = read_exact(sock, 1)[0]
        number |= (byte & 0x7F) << shift
        if not byte & 0x80:
            return number
    raise ValueError("varint too long")


def read_varint_from(data: bytes, offset: int) -> tuple[int, int]:
    number = 0
    shift = 0
    while shift <= 28:
        if offset >= len(data):
            raise ValueError("truncated varint")
        byte = data[offset]
        offset += 1
        number |= (byte & 0x7F) << shift
        if not byte & 0x80:
            return number, offset
        shift += 7
    raise ValueError("varint too long")


def write_string(text: str) -> bytes:
    raw = text.encode("utf-8")
    return write_varint(len(raw)) + raw


def pack_packet(payload: bytes) -> bytes:
    return write_varint(len(payload)) + payload


def read_packet(sock: socket.socket) -> bytes:
    length = read_varint(sock)
    if length < 1 or length > MAX_PACKET_BYTES:
        raise ValueError("unexpected packet length")
    return read_exact(sock, length)


def failure() -> dict:
    return {
        "ok": 0,
        "latency_ms": 0,
        "players_online": 0,
        "players_max": 0,
        "version": "",
    }


def ping(host: str, port: int) -> dict:
    started = time.perf_counter()
    with socket.create_connection((host, port), timeout=TIMEOUT_SECONDS) as sock:
        sock.settimeout(TIMEOUT_SECONDS)
        handshake = b"".join(
            (
                write_varint(0),
                write_varint(-1),
                write_string(host),
                struct.pack(">H", port),
                write_varint(1),
            )
        )
        sock.sendall(pack_packet(handshake))
        sock.sendall(pack_packet(write_varint(0)))
        packet = read_packet(sock)
        packet_id, offset = read_varint_from(packet, 0)
        if packet_id != 0:
            raise ValueError("unexpected status packet")
        strlen, offset = read_varint_from(packet, offset)
        raw = packet[offset:offset + strlen]
        if len(raw) != strlen:
            raise ValueError("truncated status json")
        status = json.loads(raw.decode("utf-8"))
        latency_ms = (time.perf_counter() - started) * 1000.0
        try:
            payload = struct.pack(">q", int(time.time() * 1000))
            ping_at = time.perf_counter()
            sock.sendall(pack_packet(write_varint(1) + payload))
            pong = read_packet(sock)
            pong_id, _ = read_varint_from(pong, 0)
            if pong_id == 1:
                latency_ms = (time.perf_counter() - ping_at) * 1000.0
        except (OSError, TimeoutError, ValueError, EOFError):
            pass
    players = status.get("players") if isinstance(status, dict) else {}
    version = status.get("version") if isinstance(status, dict) else {}
    if not isinstance(players, dict):
        players = {}
    version_name = ""
    if isinstance(version, dict) and version.get("name") is not None:
        version_name = str(version.get("name"))
    return {
        "ok": 1,
        "latency_ms": round(latency_ms, 3),
        "players_online": int(players.get("online") or 0),
        "players_max": int(players.get("max") or 0),
        "version": version_name,
    }


def main(argv: list[str]) -> int:
    host = argv[1] if len(argv) > 1 and argv[1] else DEFAULT_HOST
    try:
        port = int(argv[2]) if len(argv) > 2 else DEFAULT_PORT
    except ValueError:
        port = -1
    if port < 1 or port > 65535:
        result = failure()
    else:
        try:
            result = ping(host, port)
        except Exception:
            result = failure()
    json.dump(result, sys.stdout, separators=(",", ":"))
    sys.stdout.write("\n")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
