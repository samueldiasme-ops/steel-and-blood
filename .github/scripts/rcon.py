"""Manda comandos (comando::resposta esperada) ao servidor de teste por RCON."""
import socket
import struct
import sys
import time


def send(sock, kind, body):
    data = struct.pack("<ii", 1, kind) + body.encode() + b"\0\0"
    sock.sendall(struct.pack("<i", len(data)) + data)
    size = struct.unpack("<i", read(sock, 4))[0]
    reply = read(sock, size)
    return struct.unpack("<i", reply[:4])[0], reply[8:-2].decode("utf-8", "replace")


def read(sock, size):
    data = b""
    while len(data) < size:
        chunk = sock.recv(size - len(data))
        if not chunk:
            sys.exit("o servidor fechou a conexao")
        data += chunk
    return data


steps = [arg.split("::") for arg in sys.argv[1:]]
for attempt in range(20):
    try:
        sock = socket.create_connection(("127.0.0.1", 25575), timeout=120)
        break
    except OSError:
        time.sleep(3)
else:
    sys.exit("RCON indisponivel")

if send(sock, 3, "ci")[0] == -1:
    sys.exit("senha RCON recusada")

failed = False
for command, expected in steps:
    answer = send(sock, 2, command)[1]
    print(command, "->", answer)
    if expected not in answer:
        print("ERRO: esperava", expected)
        failed = True
    time.sleep(5 if command.startswith("forceload") else 2)

if failed:
    sys.exit("o servidor nao respondeu como esperado")
