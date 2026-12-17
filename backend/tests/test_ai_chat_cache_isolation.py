"""Regression tests for AI chat cache isolation and configuration invalidation."""

import unittest

from backend.app.services.ai_service import _chat_cache_key


class TestAiChatCacheIsolation(unittest.TestCase):
    def setUp(self):
        self.preferences = {
            "origin": "Pune",
            "destination": "Goa",
            "duration_days": 3,
            "budget_inr": 7500,
            "travellers_count": 2,
        }
        self.config = {
            "enabled": True,
            "primary_provider": "openai",
            "fallback_provider": "gemini",
            "openai_model": "gpt-4.1-mini",
            "gemini_model": "gemini-1.5-flash",
            "temperature": 0.3,
            "max_output_tokens": 1200,
            "system_instructions": "Ground travel answers in verified data.",
        }

    def key(self, message="Plan a Goa trip", user_id="user-a", config=None,
            openai=True, gemini=True):
        return _chat_cache_key(
            message,
            user_id,
            self.preferences,
            config or self.config,
            openai_configured=openai,
            gemini_configured=gemini,
        )

    def test_same_request_and_user_reuses_same_key(self):
        self.assertEqual(self.key(), self.key())

    def test_different_users_never_share_chat_cache_key(self):
        self.assertNotEqual(self.key(user_id="user-a"), self.key(user_id="user-b"))

    def test_different_messages_never_share_chat_cache_key(self):
        self.assertNotEqual(
            self.key(message="Plan a Goa trip"),
            self.key(message="Find a budget hotel in Goa"),
        )

    def test_model_and_system_instruction_changes_invalidate_cache(self):
        changed_model = {**self.config, "openai_model": "gpt-4.1"}
        changed_instructions = {
            **self.config,
            "system_instructions": "Only answer in Marathi and cite verified packages.",
        }
        self.assertNotEqual(self.key(), self.key(config=changed_model))
        self.assertNotEqual(self.key(), self.key(config=changed_instructions))

    def test_provider_credential_readiness_changes_invalidate_fallback_cache(self):
        self.assertNotEqual(
            self.key(openai=False, gemini=False),
            self.key(openai=True, gemini=False),
        )
        self.assertNotEqual(
            self.key(openai=True, gemini=False),
            self.key(openai=True, gemini=True),
        )


if __name__ == "__main__":
    unittest.main()
