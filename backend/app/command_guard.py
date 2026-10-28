import threading
import time
from contextlib import contextmanager

from fastapi import HTTPException, status

# Seconds that must pass before the same physical action is accepted again.
# The timer starts when the command is accepted, before MQTT, so a timeout
# does not open a second attempt immediately.
FEED_INTERVAL_SECONDS = 30
WATER_INTERVAL_SECONDS = 30
STOP_INTERVAL_SECONDS = 2

DEFAULT_INTERVALS = {
    "feed": FEED_INTERVAL_SECONDS,
    "water": WATER_INTERVAL_SECONDS,
    "stop": STOP_INTERVAL_SECONDS,
}


class CommandGuard:
    def __init__(self, intervals: dict[str, float] | None = None):
        self.intervals = dict(DEFAULT_INTERVALS if intervals is None else intervals)
        self._lock = threading.Lock()
        self._in_flight: set[str] = set()
        self._last_accepted: dict[str, float] = {}

    def reserve(self, action: str, now: float | None = None) -> None:
        moment = time.monotonic() if now is None else now
        interval = self.intervals[action]
        with self._lock:
            if action in self._in_flight:
                raise HTTPException(
                    status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                    detail="That command is already running",
                )
            previous = self._last_accepted.get(action)
            if previous is not None and moment - previous < interval:
                raise HTTPException(
                    status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                    detail="Wait before repeating that command",
                )
            self._in_flight.add(action)
            self._last_accepted[action] = moment

    def release(self, action: str) -> None:
        with self._lock:
            self._in_flight.discard(action)

    @contextmanager
    def hold(self, action: str):
        self.reserve(action)
        try:
            yield
        finally:
            self.release(action)


command_guard = CommandGuard()
