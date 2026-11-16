#!/usr/bin/env python3
"""
tts_service.py - High-Performance Neural Voice Synthesis Service
Provides ultra-natural conversational speech for PocketAssistant using edge-tts.
Prioritizes natural male voices:
  - Hebrew: he-IL-AvriNeural (Israel Natural Male)
  - English: en-US-GuyNeural (US Conversational Male) & en-US-ChristopherNeural (US Studio Male)
Includes intelligent text cleaning, automatic language detection, and thread-safe caching.
"""

import os
import re
import hashlib
import asyncio
import logging
import threading
import concurrent.futures
from typing import Optional, Dict, Tuple
from collections import OrderedDict

import edge_tts
from edge_tts import Communicate

logger = logging.getLogger("TTSService")

# Voice Constants (Male Priority)
VOICE_HEBREW_MALE = "he-IL-AvriNeural"
VOICE_ENGLISH_MALE_DEFAULT = "en-US-GuyNeural"
VOICE_ENGLISH_MALE_STUDIO = "en-US-ChristopherNeural"

# Fallback / Aliases
VOICE_ALIASES: Dict[str, str] = {
    "he": VOICE_HEBREW_MALE,
    "hebrew": VOICE_HEBREW_MALE,
    "avri": VOICE_HEBREW_MALE,
    "en": VOICE_ENGLISH_MALE_DEFAULT,
    "english": VOICE_ENGLISH_MALE_DEFAULT,
    "guy": VOICE_ENGLISH_MALE_DEFAULT,
    "christopher": VOICE_ENGLISH_MALE_STUDIO,
    "studio": VOICE_ENGLISH_MALE_STUDIO,
}

def contains_hebrew(text: str) -> bool:
    """Returns True if the text contains Hebrew characters."""
    return bool(re.search(r'[\u0590-\u05FF]', text))

def detect_voice(text: str, requested_voice: Optional[str] = None) -> str:
    """
    Selects the best male voice based on text language or explicit preference.
    If requested_voice is provided and valid, it is honored.
    If an invalid or legacy Android voice name is passed, safely falls back
    to Avri (Hebrew) or Guy (English).
    """
    if requested_voice:
        norm = requested_voice.strip().lower()
        if norm in VOICE_ALIASES:
            return VOICE_ALIASES[norm]
        if norm in ("auto", "default", ""):
            pass  # Fall through to auto detection
        elif requested_voice.endswith("Neural"):
            return requested_voice.strip()
        else:
            logger.warning(
                f"Unrecognized or legacy voice identifier '{requested_voice}'. "
                "Falling back to natural male persona."
            )

    if contains_hebrew(text):
        return VOICE_HEBREW_MALE
    return VOICE_ENGLISH_MALE_DEFAULT

def clean_text_for_speech(raw_text: str) -> str:
    """
    Sanitizes markdown, URLs, emojis, and code blocks for fluid, natural speech.
    Preserves natural punctuation (. , ? ! -) so TTS intonation remains conversational.
    """
    if not raw_text:
        return ""

    text = raw_text

    # 1. Replace multi-line code blocks
    text = re.sub(r"```[\s\S]*?```", " Here is the code. ", text)

    # 2. Inline code / backticks
    text = re.sub(r"`([^`]+)`", r"\1", text)

    # 3. Markdown links: [Title](url) -> Title
    text = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", text)

    # 4. Bare URLs
    text = re.sub(r"https?://\S+", " web link ", text)

    # 5. Markdown headers (# Header)
    text = re.sub(r"^#{1,6}\s*", "", text, flags=re.MULTILINE)

    # 6. Markdown bold & italics
    text = re.sub(r"\*\*([^*]+)\*\*", r"\1", text)
    text = re.sub(r"\*([^*]+)\*", r"\1", text)
    text = re.sub(r"__([^_]+)__", r"\1", text)
    text = re.sub(r"_([^_]+)_", r"\1", text)

    # 7. List bullet markers
    text = re.sub(r"^[\s]*[-*•]\s*", "", text, flags=re.MULTILINE)

    # 8. Footnote / citation markers [1], [2]
    text = re.sub(r"\[\d+\]", "", text)

    # 9. Strip non-speech emojis while keeping alphanumeric, Hebrew, Latin, and punctuation
    text = re.sub(r'[\U00010000-\U0010ffff]', '', text)

    # 10. Normalize whitespace
    text = re.sub(r"\s+", " ", text).strip()

    return text


def sanitize_rate(rate: Optional[str]) -> str:
    if not rate:
        return "+0%"
    r = rate.strip()
    if r.startswith("+-"):
        r = r[1:]
    match = re.search(r'([+-]?\d+)', r)
    if match:
        val = int(match.group(1))
        return f"+{val}%" if val >= 0 else f"{val}%"
    return "+0%"

def sanitize_pitch(pitch: Optional[str]) -> str:
    if not pitch:
        return "+0Hz"
    p = pitch.strip()
    if p.startswith("+-"):
        p = p[1:]
    match = re.search(r'([+-]?\d+)', p)
    if match:
        val = int(match.group(1))
        return f"+{val}Hz" if val >= 0 else f"{val}Hz"
    return "+0Hz"

class TTSService:
    """Thread-safe Neural TTS Service with in-memory LRU caching."""

    def __init__(self, max_cache_size: int = 150):
        self.max_cache_size = max_cache_size
        self._cache: OrderedDict[str, bytes] = OrderedDict()
        self._cache_lock = threading.Lock()

    def _cache_key(self, text: str, voice: str, rate: str, pitch: str) -> str:
        raw = f"{text}|{voice}|{rate}|{pitch}".encode("utf-8")
        return hashlib.sha256(raw).hexdigest()

    def get_cached_audio(self, text: str, voice: str, rate: str = "+0%", pitch: str = "+0Hz") -> Optional[bytes]:
        key = self._cache_key(text, voice, rate, pitch)
        with self._cache_lock:
            if key in self._cache:
                self._cache.move_to_end(key)
                return self._cache[key]
        return None

    def store_cached_audio(self, text: str, voice: str, rate: str, pitch: str, audio: bytes) -> None:
        if not audio:
            return
        key = self._cache_key(text, voice, rate, pitch)
        with self._cache_lock:
            self._cache[key] = audio
            self._cache.move_to_end(key)
            if len(self._cache) > self.max_cache_size:
                self._cache.popitem(last=False)

    async def synthesize_speech_async(
        self,
        text: str,
        voice: Optional[str] = None,
        rate: str = "+0%",
        pitch: str = "+0Hz"
    ) -> bytes:
        """Asynchronously synthesizes speech into MP3 bytes using edge-tts."""
        cleaned = clean_text_for_speech(text)
        if not cleaned:
            return b""

        selected_voice = detect_voice(cleaned, voice)
        safe_rate = sanitize_rate(rate)
        safe_pitch = sanitize_pitch(pitch)

        # Check cache
        cached = self.get_cached_audio(cleaned, selected_voice, safe_rate, safe_pitch)
        if cached is not None:
            return cached

        try:
            communicate = Communicate(cleaned, selected_voice, rate=safe_rate, pitch=safe_pitch)
            chunks = []
            async for chunk in communicate.stream():
                if chunk["type"] == "audio":
                    chunks.append(chunk["data"])

            audio_data = b"".join(chunks)
            if audio_data:
                self.store_cached_audio(cleaned, selected_voice, safe_rate, safe_pitch, audio_data)
            return audio_data
        except Exception as e:
            logger.error(f"TTS synthesis error for voice '{selected_voice}': {e}", exc_info=True)
            raise

    def synthesize_speech(
        self,
        text: str,
        voice: Optional[str] = None,
        rate: str = "+0%",
        pitch: str = "+0Hz",
        timeout: float = 12.0
    ) -> bytes:
        """
        Synchronous wrapper for thread-safe invocation.
        Handles nested event loop environments safely.
        """
        cleaned = clean_text_for_speech(text)
        if not cleaned:
            return b""

        selected_voice = detect_voice(cleaned, voice)
        safe_rate = sanitize_rate(rate)
        safe_pitch = sanitize_pitch(pitch)

        cached = self.get_cached_audio(cleaned, selected_voice, safe_rate, safe_pitch)
        if cached is not None:
            return cached

        # Check if an event loop is already running in current thread
        try:
            loop = asyncio.get_running_loop()
        except RuntimeError:
            loop = None

        if loop and loop.is_running():
            # Run in a dedicated worker thread to avoid blocking or deadlock
            with concurrent.futures.ThreadPoolExecutor(max_workers=1) as pool:
                future = pool.submit(
                    asyncio.run,
                    self.synthesize_speech_async(text, selected_voice, safe_rate, safe_pitch)
                )
                return future.result(timeout=timeout)
        else:
            return asyncio.run(
                self.synthesize_speech_async(text, selected_voice, safe_rate, safe_pitch)
            )


# Default singleton
tts_service = TTSService()

def synthesize_speech(
    text: str,
    voice: Optional[str] = None,
    rate: str = "+0%",
    pitch: str = "+0Hz",
    timeout: float = 12.0
) -> bytes:
    return tts_service.synthesize_speech(text, voice, rate, pitch, timeout=timeout)

async def synthesize_speech_async(
    text: str,
    voice: Optional[str] = None,
    rate: str = "+0%",
    pitch: str = "+0Hz"
) -> bytes:
    return await tts_service.synthesize_speech_async(text, voice, rate, pitch)

