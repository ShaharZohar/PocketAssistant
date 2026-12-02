#!/usr/bin/env python3
"""
web_search_engine.py - Unified Real-Time Web & Google Search Engine for Ollama & Claude Code
Provides real-time freshness via:
1. Google News RSS (real-time up-to-the-minute Google indexed news with exact publication dates)
2. DuckDuckGo News & Text Search with date timelimits (day, week, month)
3. Direct DuckDuckGo HTML fallback parser (high resilience, zero library dependencies)
4. Google Custom Search JSON API & SerpAPI (when API keys are present)
5. Clean web page text extraction.
"""

import os
import re
import json
import html
import urllib.request
import urllib.parse
import xml.etree.ElementTree as ET
from datetime import datetime
from typing import List, Dict, Any, Optional

try:
    from ddgs import DDGS
except ImportError:
    try:
        from duckduckgo_search import DDGS
    except ImportError:
        DDGS = None


# Temporal and recency indicator keywords (English & Hebrew)
TEMPORAL_KEYWORDS = {
    # English
    "latest", "recent", "today", "yesterday", "now", "current", "currently",
    "news", "new", "update", "updates", "updated", "release", "releases",
    "version", "versions", "election", "weather", "score", "scores", "2026",
    "breakthrough", "announcement", "developments",
    # Hebrew
    "חדשות", "היום", "אתמול", "עכשיו", "אחרון", "אחרונה", "אחרונים", "אחרונות",
    "עדכון", "עדכונים", "מה קורה", "מה קרה", "מזג אוויר", "גרסה", "הכי חדש",
    "הכי חדשה", "תוצאות", "בחירות"
}


def is_temporal_query(query: str) -> bool:
    """Returns True if the query is seeking real-time, recent, or current information."""
    lower = query.lower()
    for kw in TEMPORAL_KEYWORDS:
        if kw in lower:
            return True
    return False


def is_hebrew_text(text: str) -> bool:
    """Detects Hebrew unicode characters in string."""
    return bool(re.search(r'[\u0590-\u05FF]', text))


def search_google_news_rss(query: str, max_results: int = 5) -> List[Dict[str, Any]]:
    """
    Fetches real-time, authentic Google News results using official Google News RSS.
    Free, zero API key required, updated continuously with exact publication timestamps.
    """
    try:
        if is_hebrew_text(query):
            url = f"https://news.google.com/rss/search?q={urllib.parse.quote(query)}&hl=he&gl=IL&ceid=IL:he"
        else:
            url = f"https://news.google.com/rss/search?q={urllib.parse.quote(query)}&hl=en-US&gl=US&ceid=US:en"

        req = urllib.request.Request(
            url,
            headers={
                "User-Agent": "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36",
                "Accept": "application/rss+xml, application/xml, text/xml, */*"
            }
        )
        with urllib.request.urlopen(req, timeout=6) as resp:
            content = resp.read()
            root = ET.fromstring(content)
            items = root.findall(".//item")
            results = []
            for item in items[:max_results]:
                raw_title = item.find("title").text if item.find("title") is not None else ""
                link = item.find("link").text if item.find("link") is not None else ""
                pub_date = item.find("pubDate").text if item.find("pubDate") is not None else ""
                desc = item.find("description").text if item.find("description") is not None else ""
                source_elem = item.find("source")
                source_name = source_elem.text if source_elem is not None else "Google News"

                clean_title = html.unescape(raw_title).strip()
                clean_desc = html.unescape(re.sub(r'<[^>]+>', ' ', desc)).strip()

                results.append({
                    "title": clean_title,
                    "url": link,
                    "snippet": clean_desc or clean_title,
                    "date": pub_date,
                    "source": f"Google News ({source_name})"
                })
            return results
    except Exception as e:
        print(f"[WebSearch] Google News RSS error for '{query}': {e}")
        return []


def search_duckduckgo_news(query: str, max_results: int = 5) -> List[Dict[str, Any]]:
    """Performs news search using DuckDuckGo DDGS news."""
    if not DDGS:
        return []
    try:
        with DDGS() as ddgs:
            raw = list(ddgs.news(query, max_results=max_results))
            results = []
            for r in raw:
                results.append({
                    "title": html.unescape(r.get("title", "")).strip(),
                    "url": r.get("url", ""),
                    "snippet": html.unescape(r.get("body", "")).strip(),
                    "date": r.get("date", ""),
                    "source": f"DuckDuckGo News ({r.get('source', 'Web')})"
                })
            return results
    except Exception as e:
        print(f"[WebSearch] DDGS News error for '{query}': {e}")
        return []


def search_duckduckgo_text(query: str, timelimit: Optional[str] = None, max_results: int = 5) -> List[Dict[str, Any]]:
    """Performs web text search using DuckDuckGo DDGS with optional timelimit ('d', 'w', 'm')."""
    if not DDGS:
        return []
    try:
        with DDGS() as ddgs:
            kwargs = {"max_results": max_results}
            if timelimit:
                kwargs["timelimit"] = timelimit
            raw = list(ddgs.text(query, **kwargs))
            results = []
            for r in raw:
                results.append({
                    "title": html.unescape(r.get("title", "")).strip(),
                    "url": r.get("href", ""),
                    "snippet": html.unescape(r.get("body", "")).strip(),
                    "date": "",
                    "source": "DuckDuckGo Web"
                })
            return results
    except Exception as e:
        print(f"[WebSearch] DDGS Text error for '{query}': {e}")
        return []


def search_duckduckgo_html(query: str, max_results: int = 5) -> List[Dict[str, Any]]:
    """
    Direct DuckDuckGo HTML POST scraper fallback.
    Independent of third-party library internals, resilient to 'No results found' library bugs.
    """
    try:
        data = urllib.parse.urlencode({"q": query}).encode("utf-8")
        req = urllib.request.Request(
            "https://html.duckduckgo.com/html/",
            data=data,
            headers={
                "User-Agent": "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36",
                "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
            }
        )
        with urllib.request.urlopen(req, timeout=6) as resp:
            html_text = resp.read().decode("utf-8", errors="ignore")
            # Extract result blocks
            items = re.findall(
                r'<h2 class="result__title">.*?<a rel="nofollow" class="result__a" href="([^"]+)">(.*?)</a>.*?<a class="result__snippet"[^>]*>(.*?)</a>',
                html_text,
                re.DOTALL
            )
            results = []
            for url, title, snippet in items[:max_results]:
                clean_url = url
                # If wrapped in DDG redirect (/l/?kh=-1&uddg=...):
                if "/l/?" in clean_url and "uddg=" in clean_url:
                    parsed = urllib.parse.parse_qs(urllib.parse.urlparse(clean_url).query)
                    if "uddg" in parsed:
                        clean_url = parsed["uddg"][0]

                clean_title = html.unescape(re.sub(r'<[^>]+>', '', title)).strip()
                clean_snippet = html.unescape(re.sub(r'<[^>]+>', '', snippet)).strip()
                results.append({
                    "title": clean_title,
                    "url": clean_url,
                    "snippet": clean_snippet,
                    "date": "",
                    "source": "DuckDuckGo HTML"
                })
            return results
    except Exception as e:
        print(f"[WebSearch] DDG HTML fallback error: {e}")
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
        req = urllib.request.Request(url, headers={"User-Agent": "PocketAssistant/1.0"})
        with urllib.request.urlopen(req, timeout=8) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            items = data.get("items", [])
            results = []
            for item in items[:max_results]:
                results.append({
                    "title": item.get("title", ""),
                    "url": item.get("link", ""),
                    "snippet": item.get("snippet", ""),
                    "date": "",
                    "source": "Google Custom Search"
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
        req = urllib.request.Request(url, headers={"User-Agent": "PocketAssistant/1.0"})
        with urllib.request.urlopen(req, timeout=8) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            items = data.get("organic_results", [])
            results = []
            for item in items[:max_results]:
                results.append({
                    "title": item.get("title", ""),
                    "url": item.get("link", ""),
                    "snippet": item.get("snippet", ""),
                    "date": item.get("date", ""),
                    "source": "Google (SerpAPI)"
                })
            return results
    except Exception as e:
        print(f"[WebSearch] SerpAPI error: {e}")
        return []


def search(query: str, max_results: int = 5, engine: str = "auto") -> List[Dict[str, Any]]:
    """
    Unified multi-tier fresh search engine.
    Blends real-time dated news (Google News RSS, DDG News) with official web documents
    (DuckDuckGo timelimited text and direct HTML parser) for complete and up-to-date answers.
    """
    google_key = os.environ.get("GOOGLE_API_KEY") or os.environ.get("GOOGLE_SEARCH_KEY")
    google_cse = os.environ.get("GOOGLE_CSE_ID") or os.environ.get("GOOGLE_SEARCH_CX")
    serp_key = os.environ.get("SERPAPI_API_KEY")

    results = []
    seen_urls = set()

    def add_results(items: List[Dict[str, Any]], limit: Optional[int] = None):
        count = 0
        for item in items:
            if limit is not None and count >= limit:
                break
            url = item.get("url", "")
            if url and url not in seen_urls:
                seen_urls.add(url)
                results.append(item)
                count += 1

    # 1. Official Google CSE or SerpAPI if credentials configured
    if engine.lower() in ("google", "auto"):
        if google_key and google_cse:
            add_results(search_google_cse(query, google_key, google_cse, max_results))
        elif serp_key:
            add_results(search_serpapi(query, serp_key, max_results))

    temporal = is_temporal_query(query)

    if temporal:
        # For temporal queries, allocate half to real-time Google News and half to web releases/docs
        news_quota = max(2, max_results // 2)
        web_quota = max_results - news_quota

        # 2a. Real-time Google News RSS
        gn_results = search_google_news_rss(query, max_results=news_quota)
        add_results(gn_results, limit=news_quota)

        # 2b. DDGS News if Google News gave fewer than quota
        if len(results) < news_quota:
            ddg_news = search_duckduckgo_news(query, max_results=news_quota - len(results))
            add_results(ddg_news, limit=news_quota - len(results))

        # 3. DuckDuckGo Web text with month timelimit (to get official release pages/docs)
        ddg_text_m = search_duckduckgo_text(query, timelimit="m", max_results=web_quota)
        add_results(ddg_text_m, limit=web_quota)

        # 4. Fallback to DDG HTML parser or unbound text if still needed
        if len(results) < max_results:
            ddg_html = search_duckduckgo_html(query, max_results=max_results - len(results))
            add_results(ddg_html, limit=max_results - len(results))

    else:
        # For general queries, prioritize web text and fallback to news
        ddg_text = search_duckduckgo_text(query, timelimit=None, max_results=max_results)
        add_results(ddg_text, limit=max_results)

        if len(results) < max_results:
            ddg_html = search_duckduckgo_html(query, max_results=max_results - len(results))
            add_results(ddg_html, limit=max_results - len(results))

        if len(results) < max_results:
            gn_results = search_google_news_rss(query, max_results=max_results - len(results))
            add_results(gn_results, limit=max_results - len(results))

    return results[:max_results]


def fetch_page_text(url: str, max_chars: int = 3000) -> str:
    """Fetches a web page URL and extracts clean readable plain text."""
    try:
        req = urllib.request.Request(
            url,
            headers={
                "User-Agent": "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36",
                "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
            }
        )
        with urllib.request.urlopen(req, timeout=10) as resp:
            content_type = resp.headers.get("Content-Type", "").lower()
            if "pdf" in content_type or "image" in content_type:
                return f"[Binary file of type {content_type} cannot be read as text]"

            charset = "utf-8"
            if "charset=" in content_type:
                charset = content_type.split("charset=")[-1].split(";")[0].strip()

            html_raw = resp.read().decode(charset, errors="ignore")
            # Strip script, style, header, footer, nav
            cleaned = re.sub(r"<(script|style|nav|footer|header|aside)[^>]*>.*?</\1>", "", html_raw, flags=re.DOTALL | re.IGNORECASE)
            # Remove html tags
            text = re.sub(r"<[^>]+>", " ", cleaned)
            # Normalize whitespace & decode entities
            text = html.unescape(re.sub(r"\s+", " ", text)).strip()
            return text[:max_chars]
    except Exception as e:
        return f"Error fetching web page {url}: {e}"


def format_search_results_markdown(query: str, results: List[Dict[str, Any]]) -> str:
    """Formats search results into a clean markdown document with explicit publication dates for LLM consumption."""
    if not results:
        return f"No search results found for query: \"{query}\"."

    lines = [f"### Web Search Results for: \"{query}\""]
    for i, r in enumerate(results, 1):
        title = r.get("title", f"Result {i}")
        url = r.get("url", "")
        snippet = r.get("snippet", "")
        source = r.get("source", "Web")
        date = r.get("date", "").strip()

        date_header = f" (Published: {date})" if date else ""
        lines.append(f"[{i}] [{title}]({url}) - *{source}*{date_header}")
        if snippet:
            lines.append(f"    {snippet}")
        lines.append("")
    return "\n".join(lines)


if __name__ == "__main__":
    import sys
    q = sys.argv[1] if len(sys.argv) > 1 else "latest Python release"
    print(f"Testing search for: {q}\n")
    res = search(q, max_results=4)
    print(format_search_results_markdown(q, res))
