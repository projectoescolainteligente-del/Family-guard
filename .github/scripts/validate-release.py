import hashlib
import json
import os
import pathlib
import sys

def fail(message):
    print("::error::" + message, file=sys.stderr)
    raise SystemExit(1)

try:
    project = pathlib.Path(".")
    package = os.environ["APPLICATION_ID"]

    cert = pathlib.Path(
        os.environ["CERT_PATH"]
    ).read_bytes()

    expected_sha1 = hashlib.sha1(cert).hexdigest()

    files = list(
        project.glob(
            "public/assets/aistudio/google-services*.json"
        )
    )

    if len(files) != 1:
        fail("Configuracao Firebase original ausente ou ambigua.")

    original = json.loads(
        files[0].read_text(encoding="utf-8-sig")
    )

    received = json.loads(
        (project / "app/google-services.json")
        .read_text(encoding="utf-8-sig")
    )

    if received["project_info"]["project_id"] != original["project_info"]["project_id"]:
        fail("O ficheiro pertence a outro projecto Firebase.")

    if received["project_info"]["project_number"] != original["project_info"]["project_number"]:
        fail("Numero do projecto Firebase incorrecto.")

    matches = [
        c for c in received["client"]
        if c.get("client_info", {})
        .get("android_client_info", {})
        .get("package_name") == package
    ]

    if len(matches) != 1:
        fail("Cliente Android incorrecto.")

    clients = matches[0].get("oauth_client", [])

    if not any(
        c.get("client_type") == 3 and c.get("client_id")
        for c in clients
    ):
        fail("OAuth Web client em falta.")

    if not any(
        c.get("client_type") == 1
        and c.get("android_info", {}).get("package_name") == package
        and c.get("android_info", {})
        .get("certificate_hash", "")
        .replace(":", "").lower() == expected_sha1
        for c in clients
    ):
        fail("SHA-1 da chave definitiva ausente no Firebase.")

except (OSError, ValueError, KeyError, TypeError, AttributeError):
    fail("Configuracao Firebase ou certificado invalido.")

print("Firebase e certificado de assinatura verificados.")
