#!/usr/bin/env python3
"""
web_search_engine.py - Unified Web & Google Search Engine for Ollama and Claude Code
Supports DuckDuckGo (free, instant, no API key needed), Google Custom Search API,
and SerpAPI, with automatic fallback and clean web page text extraction.
"""

import os
import re
import json
import urllib.request
import urllib.parse
from typing import List, Dict, Any, Optional

try:
    from ddgs import DDGS
except ImportError:
    try:
        from duckduckgo_search import DDGS
    except ImportError:
        DDGS = None


def search_duckduckgo(query: str, max_results: int = 5) -> List[Dict[str, Any]]:
    """Performs search using DuckDuckGo via DDGS."""
    if not DDGS:
        return []
    try:
        with DDGS() as ddgs:
            raw = list(ddgs.text(query, max_results=max_results))
            results = []
            for r in raw:
                results.append({
                    "title": r.get("title", ""),
                    "url": r.get("href", ""),
                    "snippet": r.get("body", ""),
                    "source": "DuckDuckGo"
                })
            return results
    except Exception as e:
        print(f"[WebSearch] DuckDuckGo search error: {e}")
        return []


def search_google_cse(query: str, api_key: str, cse_id: str, max_results: int = 5) -> List[Dict[str, Any]]:
    """Performs search using official Google Custom Search JSON API."""
    try:
        params = {
            "key": api_key,
            "cx": cse_id,
            "q": query,
            "num": min(max_results, 10)
        }
        url = f"https://www.googleapis.com/customsearch/v1?{urllib.parse.urlencode(params)}"
        req = urllib.request.Request(url, headers={"User-Agent": "ZullAssistant/1.0"})
        with urllib.request.urlopen(req, timeout=10) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            items = data.get("items", [])
            results = []
            for item in items[:max_results]:
                results.append({
                    "title": item.get("title", ""),
                    "url": item.get("link", ""),
                    "snippet": item.get("snippet", ""),
                    "source": "Google"
                })
            return results
    except Exception as e:
        print(f"[WebSearch] Google CSE error: {e}")
        return []


def search_serpapi(query: str, api_key: str, max_results: int = 5) -> List[Dict[str, Any]]:
    """Performs search using SerpAPI Google engine."""
    try:
        params = {
            "api_key": api_key,
            "engine": "google",
            "q": query,
            "num": max_results
        }
        url = f"https://serpapi.com/search.json?{urllib.parse.urlencode(params)}"
        req = urllib.request.Request(url, headers={"User-Agent": "ZullAssistant/1.0"})
        with urllib.request.urlopen(req, timeout=10) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            items = data.get("organic_results", [])
            results = []
            for item in items[:max_results]:
                results.append({
                    "title": item.get("title", ""),
                    "url": item.get("link", ""),
                    "snippet": item.get("snippet", ""),
                    "source": "Google (SerpAPI)"
                })
            return results
    except Exception as e:
        print(f"[WebSearch] SerpAPI error: {e}")
        return []


def search(query: str, max_results: int = 5, engine: str = "auto") -> List[Dict[str, Any]]:
    """
    Unified search entry point.
    Engine can be 'auto', 'google', or 'duckduckgo'.
    """
    google_key = os.environ.get("GOOGLE_API_KEY") or os.environ.get("GOOGLE_SEARCH_KEY")
    google_cse = os.environ.get("GOOGLE_CSE_ID") or os.environ.get("GOOGLE_SEARCH_CX")
    serp_key = os.environ.get("SERPAPI_API_KEY")

    results = []

    # If Google specifically requested or available with credentials
    if engine.lower() in ("google", "auto"):
        if google_key and google_cse:
            results = search_google_cse(query, google_key, google_cse, max_results)
        elif serp_key:
            results = search_serpapi(query, serp_key, max_results)

    # Fallback to DuckDuckGo (free, instant, works everywhere)
    if not results:
        results = search_duckduckgo(query, max_results)

    return results


def fetch_page_text(url: str, max_chars: int = 3000) -> str:
    """Fetches a web page URL and extracts clean readable plain text."""
    try:
        req = urllib.request.Request(
            url,
            headers={
                "User-Agent": "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
            }
        )
        with urllib.request.urlopen(req, timeout=12) as resp:
            content_type = resp.headers.get("Content-Type", "").lower()
            if "pdf" in content_type or "image" in content_type:
                return f"[Binary file of type {content_type} cannot be read as text]"
            
            charset = "utf-8"
            if "charset=" in content_type:
                charset = content_type.split("charset=")[-1].split(";")[0].strip()
            
            html = resp.read().decode(charset, errors="ignore")
            # Strip script, style, header, footer, nav
            html = re.sub(r"<(script|style|nav|footer|header|aside)[^>]*>.*?</\1>", "", html, flags=re.DOTALL | re.IGNORECASE)
            # Remove html tags
            text = re.sub(r"<[^>]+>", " ", html)
            # Normalize whitespace
            text = re.sub(r"\s+", " ", text).strip()
            return text[:max_chars]
    except Exception as e:
        return f"Error fetching web page {url}: {e}"


def format_search_results_markdown(query: str, results: List[Dict[str, Any]]) -> str:
    """Formats search results into a clean markdown document for LLM consumption."""
    if not results:
        return f"No search results found for query: \"{query}\"."

    lines = [f"### Web Search Results for: \"{query}\""]
    for i, r in enumerate(results, 1):
        title = r.get("title", f"Result {i}")
        url = r.get("url", "")
        snippet = r.get("snippet", "")
        source = r.get("source", "Web")
        lines.append(f"[{i}] [{title}]({url}) - *{source}*")
        if snippet:
            lines.append(f"    {snippet}")
        lines.append("")
    return "\n".join(lines)


if __name__ == "__main__":
    import sys
    q = sys.argv[1] if len(sys.argv) > 1 else "latest Android version"
    res = search(q, max_results=3)
    print(format_search_results_markdown(q, res))
