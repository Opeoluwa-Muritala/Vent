"""Pinned public HTTPS transport for future verified Bevy adapters."""

import http.client
import ipaddress
import json
import socket
import ssl
from urllib.parse import urlsplit


class ProviderFailure(Exception):
    def __init__(self, code, retry_after=None):
        self.code, self.retry_after = code, retry_after
        super().__init__(code)


class PinnedHTTPS(http.client.HTTPSConnection):
    def __init__(self, hostname, address):
        super().__init__(hostname, timeout=15, context=ssl.create_default_context())
        self.address = address

    def connect(self):
        sock = socket.create_connection((self.address, 443), timeout=self.timeout)
        self.sock = self._context.wrap_socket(sock, server_hostname=self.host)


def get_json(url, approved_origin, approved_hosts, token):
    parsed, origin = urlsplit(url), urlsplit(approved_origin)
    if (parsed.scheme != "https" or parsed.hostname not in approved_hosts or parsed.port not in {None, 443}
            or parsed.username or parsed.password or parsed.fragment or origin.scheme != "https"
            or (parsed.hostname, parsed.port or 443) != (origin.hostname, origin.port or 443)):
        raise ProviderFailure("destination_not_allowed")
    try:
        addresses = {result[4][0] for result in socket.getaddrinfo(parsed.hostname, 443, type=socket.SOCK_STREAM)}
        if not addresses or any(not ipaddress.ip_address(address).is_global for address in addresses):
            raise ProviderFailure("destination_not_allowed")
        connection = PinnedHTTPS(parsed.hostname, sorted(addresses)[0])
        try:
            connection.request("GET", parsed.path + ("?" + parsed.query if parsed.query else ""),
                               headers={"Authorization": "Bearer " + token, "Accept": "application/json"})
            response = connection.getresponse()
            if response.status == 429:
                from datetime import datetime, timezone
                from email.utils import parsedate_to_datetime

                value = response.getheader("Retry-After", "60")
                try:
                    retry = int(value)
                except ValueError:
                    try:
                        retry = int((parsedate_to_datetime(value) - datetime.now(timezone.utc)).total_seconds())
                    except (ValueError, TypeError):
                        retry = 60
                raise ProviderFailure("rate_limited", max(1, retry))
            if response.status in {401, 403}:
                raise ProviderFailure("credentials_or_permissions")
            if response.status == 404:
                raise ProviderFailure("event_unavailable")
            if response.status != 200:
                raise ProviderFailure("provider_unavailable")
            raw = response.read(2 * 1024 * 1024 + 1)
            if len(raw) > 2 * 1024 * 1024:
                raise ProviderFailure("provider_page_too_large")
            return json.loads(raw)
        finally:
            connection.close()
    except (OSError, ValueError, http.client.HTTPException):
        raise ProviderFailure("provider_unavailable") from None


class BevyAdapter:
    """No network requests until auth, pagination and status mapping are verified."""

    def fetch_all(self, connection, credentials, heartbeat):
        raise ProviderFailure("bevy_live_validation_required")
