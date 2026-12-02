#!/usr/bin/env python3
"""Unit tests for scripts/web_search_engine.py (drafted via local Ollama qwen2.5:7b, reviewed by Gemini)."""

import json
import os
import sys
import unittest
from unittest.mock import MagicMock, patch

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import web_search_engine


class TestWebSearchEngine(unittest.TestCase):
    def test_is_temporal_query(self):
        self.assertTrue(web_search_engine.is_temporal_query("latest Python release"))
        self.assertTrue(web_search_engine.is_temporal_query("מה קורה היום"))
        self.assertFalse(web_search_engine.is_temporal_query("binary search algorithm"))

    def test_is_hebrew_text(self):
        self.assertTrue(web_search_engine.is_hebrew_text("שלום עולם"))
        self.assertFalse(web_search_engine.is_hebrew_text("Hello world 123"))

    @patch("urllib.request.urlopen")
    def test_search_google_news_rss_english_and_hebrew(self, mock_urlopen):
        rss_xml = (
            b"<rss version='2.0'><channel>"
            b"<item><title>AI &amp; News</title><link>https://news.example/1</link>"
            b"<pubDate>Mon, 01 Dec 2026 10:00:00 GMT</pubDate>"
            b"<description>&lt;b&gt;Breaking&lt;/b&gt; update</description>"
            b"<source>Example Times</source></item>"
            b"</channel></rss>"
        )
        mock_resp = MagicMock()
        mock_resp.read.return_value = rss_xml
        mock_urlopen.return_value.__enter__.return_value = mock_resp

        res_en = web_search_engine.search_google_news_rss("latest tech", max_results=3)
        self.assertEqual(len(res_en), 1)
        self.assertEqual(res_en[0]["title"], "AI & News")
        self.assertEqual(res_en[0]["snippet"], "Breaking  update")
        self.assertIn("Google News (Example Times)", res_en[0]["source"])
        self.assertIn("hl=en-US", mock_urlopen.call_args[0][0].full_url)

        res_he = web_search_engine.search_google_news_rss("חדשות היום", max_results=3)
        self.assertEqual(len(res_he), 1)
        self.assertIn("hl=he", mock_urlopen.call_args[0][0].full_url)

    @patch("urllib.request.urlopen", side_effect=RuntimeError("timeout"))
    def test_search_google_news_rss_exception_returns_empty(self, _mock_urlopen):
        self.assertEqual(web_search_engine.search_google_news_rss("test"), [])

    def test_search_duckduckgo_news_and_text_when_ddgs_none(self):
        with patch.object(web_search_engine, "DDGS", None):
            self.assertEqual(web_search_engine.search_duckduckgo_news("q"), [])
            self.assertEqual(web_search_engine.search_duckduckgo_text("q"), [])

    def test_search_duckduckgo_news_and_text_with_mock_ddgs(self):
        mock_ddgs_instance = MagicMock()
        mock_ddgs_instance.news.return_value = [
            {"title": "News &amp; 1", "url": "https://n.com", "body": "Body", "date": "2026-12-01", "source": "BBC"}
        ]
        mock_ddgs_instance.text.return_value = [
            {"title": "Doc 1", "href": "https://d.com", "body": "Doc body"}
        ]
        mock_ddgs_cls = MagicMock()
        mock_ddgs_cls.return_value.__enter__.return_value = mock_ddgs_instance

        with patch.object(web_search_engine, "DDGS", mock_ddgs_cls):
            news = web_search_engine.search_duckduckgo_news("q", max_results=2)
            self.assertEqual(news[0]["title"], "News & 1")
            self.assertEqual(news[0]["source"], "DuckDuckGo News (BBC)")

            text = web_search_engine.search_duckduckgo_text("q", timelimit="m", max_results=2)
            self.assertEqual(text[0]["url"], "https://d.com")
            mock_ddgs_instance.text.assert_called_once_with("q", max_results=2, timelimit="m")

    @patch("urllib.request.urlopen")
    def test_search_duckduckgo_html_unwraps_redirect_and_unescapes(self, mock_urlopen):
        html_body = (
            '<h2 class="result__title">'
            '<a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?kh=-1&uddg=https%3A%2F%2Fexample.com%2Fpage">'
            '<b>Example</b> &amp; Title</a>'
            '<a class="result__snippet" href="#">Snippet <b>text</b></a>'
        ).encode("utf-8")
        mock_resp = MagicMock()
        mock_resp.read.return_value = html_body
        mock_urlopen.return_value.__enter__.return_value = mock_resp

        res = web_search_engine.search_duckduckgo_html("example", max_results=3)
        self.assertEqual(len(res), 1)
        self.assertEqual(res[0]["url"], "https://example.com/page")
        self.assertEqual(res[0]["title"], "Example & Title")
        self.assertEqual(res[0]["snippet"], "Snippet text")

    @patch("urllib.request.urlopen")
    def test_search_google_cse_and_serpapi(self, mock_urlopen):
        mock_resp = MagicMock()
        mock_resp.read.side_effect = [
            json.dumps({"items": [{"title": "G1", "link": "https://g.com", "snippet": "gs"}]}).encode("utf-8"),
            json.dumps({"organic_results": [{"title": "S1", "link": "https://s.com", "snippet": "ss", "date": "1d"}]}).encode("utf-8"),
        ]
        mock_urlopen.return_value.__enter__.return_value = mock_resp

        cse = web_search_engine.search_google_cse("q", "key", "cx", max_results=2)
        self.assertEqual(cse[0]["source"], "Google Custom Search")
        self.assertEqual(cse[0]["url"], "https://g.com")

        serp = web_search_engine.search_serpapi("q", "skey", max_results=2)
        self.assertEqual(serp[0]["source"], "Google (SerpAPI)")
        self.assertEqual(serp[0]["url"], "https://s.com")

    def test_search_unified_temporal_deduplicates_and_uses_env_keys(self):
        with patch.dict(os.environ, {"GOOGLE_API_KEY": "k", "GOOGLE_CSE_ID": "cx"}, clear=False), \
             patch("web_search_engine.search_google_cse", return_value=[{"title": "CSE", "url": "https://dup.com", "snippet": "s"}]), \
             patch("web_search_engine.search_google_news_rss", return_value=[{"title": "GN", "url": "https://dup.com", "snippet": "s"}, {"title": "GN2", "url": "https://gn2.com", "snippet": "s"}]), \
             patch("web_search_engine.search_duckduckgo_news", return_value=[]), \
             patch("web_search_engine.search_duckduckgo_text", return_value=[{"title": "DT", "url": "https://dt.com", "snippet": "s"}]), \
             patch("web_search_engine.search_duckduckgo_html", return_value=[]):
            res = web_search_engine.search("latest news", max_results=4)
            urls = [r["url"] for r in res]
            self.assertEqual(urls, ["https://dup.com", "https://gn2.com", "https://dt.com"])

    @patch("urllib.request.urlopen")
    def test_fetch_page_text_html_binary_and_truncation(self, mock_urlopen):
        mock_resp = MagicMock()
        mock_resp.headers.get.return_value = "text/html; charset=utf-8"
        mock_resp.read.return_value = b"<html><script>bad()</script><nav>nav</nav><p>Hello &amp; World</p></html>"
        mock_urlopen.return_value.__enter__.return_value = mock_resp

        self.assertEqual(web_search_engine.fetch_page_text("https://a.com"), "Hello & World")
        self.assertEqual(web_search_engine.fetch_page_text("https://a.com", max_chars=5), "Hello")

        mock_resp.headers.get.return_value = "application/pdf"
        self.assertIn("Binary file of type application/pdf", web_search_engine.fetch_page_text("https://a.com/x.pdf"))

    def test_format_search_results_markdown(self):
        self.assertEqual(
            web_search_engine.format_search_results_markdown("test", []),
            'No search results found for query: "test".',
        )
        md = web_search_engine.format_search_results_markdown(
            "test",
            [{"title": "T1", "url": "https://a.com", "snippet": "Snip", "source": "Web", "date": "2026-12-01"}],
        )
        self.assertIn("[1] [T1](https://a.com) - *Web* (Published: 2026-12-01)", md)
        self.assertIn("    Snip", md)


if __name__ == "__main__":
    unittest.main()
