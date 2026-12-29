"""Manda um comando ao servidor de teste por RCON e confere a resposta."""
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


command, expected = sys.argv[1], sys.argv[2]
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
answer = send(sock, 2, command)[1]
print("resposta do servidor:", answer)
if expected not in answer:
    sys.exit("o comando nao respondeu como esperado")
