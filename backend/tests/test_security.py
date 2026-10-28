import os
import unittest
from unittest.mock import Mock

from fastapi import HTTPException

from app.auth import keys_match, require_api_key, require_configured_key
from app.command_guard import CommandGuard
from app.mqtt_client import apply_mqtt_credentials


class AuthTests(unittest.TestCase):
    def tearDown(self):
        os.environ.pop("CATFEEDER_API_KEY", None)

    def test_matching_keys(self):
        self.assertTrue(keys_match("a" * 32, "a" * 32))

    def test_different_keys_do_not_match(self):
        self.assertFalse(keys_match("a" * 32, "b" * 32))
        self.assertFalse(keys_match("", "a" * 32))
        self.assertFalse(keys_match("a" * 31, "a" * 32))

    def test_missing_or_wrong_header_is_unauthorized(self):
        os.environ["CATFEEDER_API_KEY"] = "c" * 32
        for supplied in (None, "", "wrong-key"):
            with self.assertRaises(HTTPException) as caught:
                require_api_key(supplied)
            self.assertEqual(caught.exception.status_code, 401)

    def test_correct_header_is_accepted(self):
        os.environ["CATFEEDER_API_KEY"] = "d" * 32
        require_api_key("d" * 32)

    def test_startup_rejects_a_short_key(self):
        os.environ["CATFEEDER_API_KEY"] = "too-short"
        with self.assertRaises(RuntimeError):
            require_configured_key()

    def test_startup_accepts_a_long_key(self):
        os.environ["CATFEEDER_API_KEY"] = "e" * 32
        require_configured_key()


class CommandGuardTests(unittest.TestCase):
    def setUp(self):
        self.guard = CommandGuard({"feed": 30, "water": 30, "stop": 2})

    def test_feed_cooldown_does_not_block_water_or_stop(self):
        self.guard.reserve("feed", now=0)
        self.guard.release("feed")
        self.guard.reserve("water", now=1)
        self.guard.release("water")
        self.guard.reserve("stop", now=1)
        self.guard.release("stop")

    def test_repeated_feed_is_rejected_until_the_interval_passes(self):
        self.guard.reserve("feed", now=0)
        self.guard.release("feed")
        with self.assertRaises(HTTPException) as caught:
            self.guard.reserve("feed", now=29)
        self.assertEqual(caught.exception.status_code, 429)
        self.guard.reserve("feed", now=30)
        self.guard.release("feed")

    def test_in_flight_command_is_rejected(self):
        self.guard.reserve("water", now=0)
        with self.assertRaises(HTTPException) as caught:
            self.guard.reserve("water", now=100)
        self.assertEqual(caught.exception.status_code, 429)
        self.guard.release("water")
        self.guard.reserve("water", now=100)

    def test_hold_releases_after_an_error(self):
        with self.assertRaises(RuntimeError):
            with self.guard.hold("stop"):
                raise RuntimeError("mqtt failed")
        self.guard._last_accepted["stop"] = 0
        self.guard.reserve("stop", now=2)


class MqttCredentialTests(unittest.TestCase):
    def tearDown(self):
        os.environ.pop("MQTT_USERNAME", None)
        os.environ.pop("MQTT_PASSWORD", None)

    def test_missing_credentials_stay_anonymous(self):
        client = Mock()
        apply_mqtt_credentials(client)
        client.username_pw_set.assert_not_called()

    def test_both_credentials_are_applied(self):
        os.environ["MQTT_USERNAME"] = "catfeeder-api"
        os.environ["MQTT_PASSWORD"] = "local-test-password"
        client = Mock()
        apply_mqtt_credentials(client)
        client.username_pw_set.assert_called_once_with(
            "catfeeder-api",
            "local-test-password",
        )

    def test_partial_credentials_fail_closed(self):
        os.environ["MQTT_USERNAME"] = "catfeeder-api"
        client = Mock()
        with self.assertRaises(RuntimeError):
            apply_mqtt_credentials(client)
        client.username_pw_set.assert_not_called()


if __name__ == "__main__":
    unittest.main()
