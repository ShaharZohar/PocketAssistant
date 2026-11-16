#!/usr/bin/env python3
"""
test_tts_service.py - Unit Tests for Neural TTS Service
Verifies Hebrew/English language detection, voice persona selection,
text sanitization, LRU caching, and speech synthesis logic.
"""

import sys
import os
import unittest
from unittest.mock import patch, MagicMock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tts_service
from tts_service import (
    TTSService,
    contains_hebrew,
    detect_voice,
    clean_text_for_speech,
    VOICE_HEBREW_MALE,
    VOICE_ENGLISH_MALE_DEFAULT,
    VOICE_ENGLISH_MALE_STUDIO,
)

class TestTTSService(unittest.TestCase):

    def test_contains_hebrew(self):
        self.assertTrue(contains_hebrew("שלום עולם"))
        self.assertTrue(contains_hebrew("Hello שלום"))
        self.assertTrue(contains_hebrew("בדיקה 123"))
        self.assertFalse(contains_hebrew("Hello world!"))
        self.assertFalse(contains_hebrew("12345!@#$%"))
        self.assertFalse(contains_hebrew(""))

    def test_detect_voice(self):
        # Auto-routing based on language
        self.assertEqual(detect_voice("שלום עולם"), VOICE_HEBREW_MALE)
        self.assertEqual(detect_voice("Hello world"), VOICE_ENGLISH_MALE_DEFAULT)
        self.assertEqual(detect_voice("Hello שלום"), VOICE_HEBREW_MALE)

        # Aliases
        self.assertEqual(detect_voice("Hello", "christopher"), VOICE_ENGLISH_MALE_STUDIO)
        self.assertEqual(detect_voice("Hello", "guy"), VOICE_ENGLISH_MALE_DEFAULT)
        self.assertEqual(detect_voice("Hello", "avri"), VOICE_HEBREW_MALE)
        self.assertEqual(detect_voice("Hello", "he"), VOICE_HEBREW_MALE)
        self.assertEqual(detect_voice("Hello", "en"), VOICE_ENGLISH_MALE_DEFAULT)

        # Explicit custom voice tag
        self.assertEqual(detect_voice("Hello", "en-GB-RyanNeural"), "en-GB-RyanNeural")

    def test_clean_text_for_speech(self):
        # Code block replacement
        raw = "Check this code:\n```python\nprint('hello')\n```\nAll done."
        cleaned = clean_text_for_speech(raw)
        self.assertIn("Here is the code.", cleaned)
        self.assertNotIn("print('hello')", cleaned)

        # Inline backticks
        self.assertEqual(clean_text_for_speech("Run `git status` now"), "Run git status now")

        # Markdown links
        self.assertEqual(clean_text_for_speech("Read [Documentation](https://example.com/doc)"), "Read Documentation")

        # Bare URLs
        self.assertEqual(clean_text_for_speech("Visit https://example.com today"), "Visit web link today")

        # Bold & Italics
        self.assertEqual(clean_text_for_speech("This is **bold** and *italic* text"), "This is bold and italic text")

        # Emojis stripped while Hebrew and punctuation preserved
        raw_emojis = "שלום חבר! 🚀🎉 זה עובד מצוין."
        cleaned_emojis = clean_text_for_speech(raw_emojis)
        self.assertEqual(cleaned_emojis, "שלום חבר! זה עובד מצוין.")

        # Empty / whitespace
        self.assertEqual(clean_text_for_speech(""), "")
        self.assertEqual(clean_text_for_speech("   \n\t  "), "")

    def test_lru_cache(self):
        service = TTSService(max_cache_size=3)

        # Cache miss
        self.assertIsNone(service.get_cached_audio("hello", "en-US-GuyNeural"))

        # Cache store & hit
        service.store_cached_audio("hello", "en-US-GuyNeural", "+0%", "+0Hz", b"audio_hello")
        self.assertEqual(service.get_cached_audio("hello", "en-US-GuyNeural"), b"audio_hello")

        # Add items up to capacity
        service.store_cached_audio("item2", "en-US-GuyNeural", "+0%", "+0Hz", b"audio2")
        service.store_cached_audio("item3", "en-US-GuyNeural", "+0%", "+0Hz", b"audio3")
        self.assertIsNotNone(service.get_cached_audio("hello", "en-US-GuyNeural"))

        # Adding 4th item triggers eviction of oldest
        service.store_cached_audio("item4", "en-US-GuyNeural", "+0%", "+0Hz", b"audio4")
        # item2 should be evicted because "hello" was refreshed recently
        self.assertIsNone(service.get_cached_audio("item2", "en-US-GuyNeural"))
        self.assertIsNotNone(service.get_cached_audio("item4", "en-US-GuyNeural"))

    def test_synthesize_speech_empty(self):
        service = TTSService()
        self.assertEqual(service.synthesize_speech(""), b"")
        self.assertEqual(service.synthesize_speech("   "), b"")

    @patch("tts_service.Communicate")
    def test_synthesize_speech_mocked(self, mock_communicate_cls):
        # Create an async generator for mock communicate.stream()
        async def fake_stream():
            yield {"type": "audio", "data": b"CHUNK_1_"}
            yield {"type": "other", "data": b"METADATA"}
            yield {"type": "audio", "data": b"CHUNK_2"}

        mock_instance = MagicMock()
        mock_instance.stream = fake_stream
        mock_communicate_cls.return_value = mock_instance

        service = TTSService()
        audio = service.synthesize_speech("Testing voice synthesis", voice="en-US-GuyNeural")

        self.assertEqual(audio, b"CHUNK_1_CHUNK_2")
        mock_communicate_cls.assert_called_once_with(
            "Testing voice synthesis",
            "en-US-GuyNeural",
            rate="+0%",
            pitch="+0Hz"
        )


if __name__ == "__main__":
    unittest.main()

