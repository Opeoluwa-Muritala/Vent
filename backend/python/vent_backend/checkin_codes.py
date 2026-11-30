"""The existing Ktor session_secrets check-in protocol, shared across APIs."""

import base64
import binascii
import hmac
import time

from flask import abort


def encode(value):
    return base64.urlsafe_b64encode(value).rstrip(b"=").decode("ascii")


def issue(row, kind):
    if not row.secret:
        abort(409, description="Session check-in secret is not configured")
    value = int(time.time()) // 30 if kind == "SCREEN" else row.printed_epoch
    payload = encode(f"{kind}|{row.id}|{value}".encode())
    signature = hmac.digest(row.secret.hmac_key, payload.encode("ascii"), "sha256")
    return payload + "." + encode(signature)


def verify(row, token):
    if not row.secret or not 32 <= len(token) <= 2048:
        abort(400, description="Invalid check-in code")
    try:
        payload, encoded_signature = token.split(".")
        signature = base64.b64decode(
            encoded_signature + "=" * (-len(encoded_signature) % 4), altchars=b"-_", validate=True
        )
        expected = hmac.digest(row.secret.hmac_key, payload.encode("ascii"), "sha256")
        if not hmac.compare_digest(signature, expected):
            raise ValueError("invalid signature")
        fields = (
            base64.b64decode(payload + "=" * (-len(payload) % 4), altchars=b"-_", validate=True).decode().split("|")
        )
        kind, session_id, value = fields
        value = int(value)
        valid = (kind == "SCREEN" and value in {int(time.time()) // 30, int(time.time()) // 30 - 1}) or (
            kind == "PRINTED" and value == row.printed_epoch
        )
        if session_id != row.id or not valid:
            raise ValueError("invalid session or time")
        return kind
    except (ValueError, TypeError, UnicodeError, binascii.Error):
        abort(400, description="Invalid check-in code")
