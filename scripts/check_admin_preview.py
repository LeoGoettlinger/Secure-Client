#!/usr/bin/env python3
"""Prueft die Bilder des Admin-Menues auf Ueberlauf.

Das Werkzeug zeichnet die Seiten des Admin-Menues mit denselben Regeln, mit
denen der Bildschirm zeichnet (scripts/AdminScreenPreview.java). Fuer die
Pruefung zeichnet es eine Maske: nur der Inhalt des Feldes steht darin, in
Magenta (Text) und in Gruen (Schaltflaechen). Alles andere fehlt.

Dieses Skript prueft die Maske:

  * Der Text des Inhalts liegt vollstaendig im Feld.
  * Die Schaltflaechen des Inhalts liegen vollstaendig im Feld.
  * Der Text steht nicht auf der Zeile der Seiten und nicht auf der
    Schaltflaeche unten.

Aufruf:

    python3 scripts/check_admin_preview.py [MASKENORDNER] [BREITE] [HOEHE]
"""

from __future__ import annotations

import pathlib
import struct
import sys
import zlib

# Die Farben der Maske.
MASK_TEXT = (0xFF, 0x00, 0xFF)
MASK_BUTTON = (0x00, 0xFF, 0x00)


def lies_png(pfad: pathlib.Path) -> tuple[int, int, list[tuple[int, int, int]]]:
    """Liest ein PNG und gibt die Groesse und die Farben der Punkte zurueck."""
    daten = pfad.read_bytes()
    pos = 8
    idat = b""
    breite = hoehe = tiefe = art = 0

    while pos < len(daten):
        laenge = struct.unpack(">I", daten[pos : pos + 4])[0]
        art_block = daten[pos + 4 : pos + 8]
        block = daten[pos + 8 : pos + 8 + laenge]

        if art_block == b"IHDR":
            breite, hoehe, tiefe, art = struct.unpack(">IIBB", block[:10])
        elif art_block == b"IDAT":
            idat += block

        pos += 12 + laenge

    if tiefe != 8:
        raise SystemExit(f"{pfad}: nur 8 Bit je Farbe unterstuetzt")

    kanäle = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[art]
    roh = zlib.decompress(idat)
    breite_bytes = breite * kanäle
    ausgabe = bytearray()
    vorher = bytearray(breite_bytes)
    pos = 0

    for _ in range(hoehe):
        filt = roh[pos]
        pos += 1
        zeile = bytearray(roh[pos : pos + breite_bytes])
        pos += breite_bytes

        if filt == 1:
            for x in range(kanäle, breite_bytes):
                zeile[x] = (zeile[x] + zeile[x - kanäle]) & 0xFF
        elif filt == 2:
            for x in range(breite_bytes):
                zeile[x] = (zeile[x] + vorher[x]) & 0xFF
        elif filt == 3:
            for x in range(breite_bytes):
                a = zeile[x - kanäle] if x >= kanäle else 0
                zeile[x] = (zeile[x] + ((a + vorher[x]) >> 1)) & 0xFF
        elif filt == 4:
            for x in range(breite_bytes):
                a = zeile[x - kanäle] if x >= kanäle else 0
                b = vorher[x]
                c = vorher[x - kanäle] if x >= kanäle else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                vor = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                zeile[x] = (zeile[x] + vor) & 0xFF

        ausgabe += zeile
        vorher = zeile

    punkte = [
        tuple(ausgabe[(y * breite + x) * kanäle : (y * breite + x) * kanäle + 3])
        for y in range(hoehe)
        for x in range(breite)
    ]

    return breite, hoehe, punkte


def pruefe(ordner: pathlib.Path, breite: int, hoehe: int) -> int:
    """Prueft alle Masken und gibt die Zahl der Fehler zurueck."""
    fehler = 0

    links, rechts = 8, breite - 8
    oben, unten = 8, hoehe - 8
    tab_top = oben + 22
    content_top = tab_top + 22 + 6
    content_bottom = unten - 26
    content_links = links + 8
    content_breite = rechts - links - 16 - 6

    bilder = sorted(ordner.glob("*maske*.png"))

    if not bilder:
        print(f"FEHLER: in {ordner} liegt keine Maske")
        print("Die Masken entstehen mit: bash scripts/render_admin_screen.sh ORDNER BREITE HOEHE maske")
        return 1

    for bild in bilder:
        w, h, punkte = lies_png(bild)

        if (w, h) != (breite, hoehe):
            print(f"FEHLER: {bild.name} ist {w}x{h}, erwartet {breite}x{hoehe}")
            fehler += 1
            continue

        text = [
            (x, y)
            for y in range(h)
            for x in range(w)
            if punkte[y * w + x] == MASK_TEXT
        ]
        knoepfe = [
            (x, y)
            for y in range(h)
            for x in range(w)
            if punkte[y * w + x] == MASK_BUTTON
        ]

        if not text and not knoepfe:
            print(f"FEHLER: {bild.name} zeigt gar keinen Inhalt")
            fehler += 1
            continue

        # Der Inhalt muss vollstaendig im Feld liegen.
        aussen = [
            (x, y)
            for x, y in text + knoepfe
            if x < content_links or x >= content_links + content_breite
            or y < content_top or y >= content_bottom
        ]

        if aussen:
            print(
                f"FEHLER: {bild.name} hat {len(aussen)} Punkte ausserhalb des Feldes, "
                f"z.B. {aussen[:3]}"
            )
            fehler += 1

        # Der Text darf nicht auf der Zeile der Seiten stehen.
        auf_seiten = [(x, y) for x, y in text if tab_top <= y < content_top]

        if auf_seiten:
            print(
                f"FEHLER: {bild.name} hat {len(auf_seiten)} Zeichen auf der Zeile der "
                f"Seiten, z.B. {auf_seiten[:3]}"
            )
            fehler += 1

        # Der Text darf nicht auf der Schaltflaeche unten stehen.
        auf_fuss = [(x, y) for x, y in text if y >= content_bottom]

        if auf_fuss:
            print(
                f"FEHLER: {bild.name} hat {len(auf_fuss)} Zeichen unter dem Feld, "
                f"z.B. {auf_fuss[:3]}"
            )
            fehler += 1

    return fehler


def schreibe_png(pfad: pathlib.Path, breite: int, hoehe: int,
        punkte: list[tuple[int, int, int]]) -> None:
    """Schreibt ein einfaches PNG aus den Farben der Punkte."""
    roh = bytearray()

    for y in range(hoehe):
        roh.append(0)

        for x in range(breite):
            roh.extend(punkte[y * breite + x])

    def block(art: bytes, daten: bytes) -> bytes:
        return (
            struct.pack(">I", len(daten))
            + art
            + daten
            + struct.pack(">I", zlib.crc32(art + daten) & 0xFFFFFFFF)
        )

    kopf = struct.pack(">IIBBBBB", breite, hoehe, 8, 2, 0, 0, 0)

    pfad.write_bytes(
        b"\x89PNG\r\n\x1a\n"
        + block(b"IHDR", kopf)
        + block(b"IDAT", zlib.compress(bytes(roh)))
        + block(b"IEND", b"")
    )


def selbsttest() -> int:
    """Prueft, dass die Pruefung einen Ueberlauf auch wirklich findet."""
    import tempfile

    breite, hoehe = 854, 480
    links, rechts = 8, breite - 8
    content_top = 8 + 22 + 22 + 6
    content_bottom = hoehe - 8 - 26
    content_links = 16
    content_breite = rechts - links - 16 - 6

    fehler = 0

    with tempfile.TemporaryDirectory() as temp:
        ordner = pathlib.Path(temp)

        # Ein gutes Bild: der Text liegt im Feld.
        gut = [(0x10, 0x13, 0x18)] * (breite * hoehe)
        gut[(content_top + 5) * breite + content_links + 5] = MASK_TEXT
        schreibe_png(ordner / "gut-maske.png", breite, hoehe, gut)

        if pruefe(ordner, breite, hoehe) != 0:
            print("FEHLER: ein gutes Bild wurde als fehlerhaft gemeldet")
            fehler += 1

        # Ein schlechtes Bild: der Text steht ueber dem Rand.
        schlecht = list(gut)
        schlecht[(content_top - 3) * breite + content_links + 5] = MASK_TEXT
        schreibe_png(ordner / "schlecht-maske.png", breite, hoehe, schlecht)

        if pruefe(ordner, breite, hoehe) == 0:
            print("FEHLER: ein ueberlaufender Text wurde nicht gemeldet")
            fehler += 1

        # Ein schlechtes Bild: die Schaltflaeche steht neben dem Feld.
        seitlich = list(gut)
        seitlich[(content_top + 5) * breite + content_links + content_breite + 2] = MASK_BUTTON
        schreibe_png(ordner / "seitlich-maske.png", breite, hoehe, seitlich)

        if pruefe(ordner, breite, hoehe) == 0:
            print("FEHLER: eine Schaltflaeche neben dem Feld wurde nicht gemeldet")
            fehler += 1

    if fehler:
        print(f"\nFehler: {fehler}")
        return 1

    print("Der Selbsttest ist gruen: die Pruefung findet einen Ueberlauf.")
    return 0


def main() -> int:
    if len(sys.argv) > 1 and sys.argv[1] == "--selbsttest":
        return selbsttest()

    ordner = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "/tmp/admin-mask")
    breite = int(sys.argv[2]) if len(sys.argv) > 2 else 854
    hoehe = int(sys.argv[3]) if len(sys.argv) > 3 else 480

    fehler = pruefe(ordner, breite, hoehe)

    if fehler:
        print(f"\nFehler: {fehler}")
        return 1

    print("Die Bilder passen: der Inhalt liegt vollstaendig im Feld.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
