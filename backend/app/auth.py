import hashlib
import hmac
import os

from fastapi import Header, HTTPException, status

API_KEY_HEADER = "X-API-Key"
MIN_API_KEY_LENGTH = 32


def configured_api_key() -> str:
    return os.getenv("CATFEEDER_API_KEY", "").strip()


def require_configured_key() -> None:
    if len(configured_api_key()) < MIN_API_KEY_LENGTH:
        raise RuntimeError(
            "CATFEEDER_API_KEY is missing or shorter than "
            f"{MIN_API_KEY_LENGTH} characters"
        )


def docs_enabled() -> bool:
    return os.getenv("CATFEEDER_EXPOSE_DOCS", "").strip().lower() == "true"


def keys_match(supplied: str, expected: str) -> bool:
    if not supplied or not expected:
        return False
    return hmac.compare_digest(
        hashlib.sha256(supplied.encode()).digest(),
        hashlib.sha256(expected.encode()).digest(),
    )


def require_api_key(
    x_api_key: str | None = Header(default=None, alias=API_KEY_HEADER),
) -> None:
    supplied = (x_api_key or "").strip()
    if not keys_match(supplied, configured_api_key()):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Missing or invalid API key",
        )
