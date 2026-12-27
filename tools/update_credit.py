#!/usr/bin/env python3
"""
Owner helper to update CLOY's protected attribution constants inside:
  app/src/main/java/app/cloy/devnote/CreditGuard.java

Usage:
  python tools/update_credit.py "R. Naga Abisheik" "CLOY v3.2 · Designed by R NAGA ABISHEIK"
  python tools/update_credit.py "R. Naga Abisheik" "CLOY v3.2 · Designed by R NAGA ABISHEIK" "<your-cert-sha256>"
"""
import hashlib
import sys

K1 = [0x5A, 0x3C, 0x71, 0x2F, 0x69, 0x4D, 0x17]
K2 = [0x42, 0x19, 0x6E, 0x55, 0x37]
K3 = [0x2D, 0x7B, 0x11, 0x64, 0x3A, 0x5E]
K4 = [0x33, 0x65, 0x1F, 0x48, 0x72, 0x21]


def fmt_bytes(name: str, data: bytes, key: list[int]) -> str:
    enc = [b ^ key[i % len(key)] for i, b in enumerate(data)]
    hex_list = ", ".join(f"(byte) 0x{x:02X}" for x in enc)
    return f"    private static final byte[] {name} = {{\n            {hex_list}\n    }};"


def main() -> None:
    if len(sys.argv) < 3:
        print(__doc__)
        sys.exit(1)

    credit_name = sys.argv[1]
    footer_line = sys.argv[2]
    cert_hex = sys.argv[3].strip().lower().replace(":", "") if len(sys.argv) > 3 else ""
    eyebrow = "DESIGNED BY"
    name_sha = hashlib.sha256(credit_name.encode("utf-8")).hexdigest()

    print("// Paste these arrays into app/src/main/java/app/cloy/devnote/CreditGuard.java\n")
    print(fmt_bytes("NAME_ENC", credit_name.encode("utf-8"), K1))
    print(fmt_bytes("NAME_SHA_ENC", name_sha.encode("utf-8"), K1))
    print(fmt_bytes("EYEBROW_ENC", eyebrow.encode("utf-8"), K2))
    print(fmt_bytes("FOOTER_ENC", footer_line.encode("utf-8"), K3))
    if cert_hex:
        print(fmt_bytes("CERT_ENC", cert_hex.encode("utf-8"), K4))


if __name__ == "__main__":
    main()
