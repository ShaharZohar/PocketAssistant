#!/usr/bin/env python3
"""
permission_gate.py - Zero-dependency Remote Approval Gate for PocketAssistant.

Posts an interactive approval request to the PocketAssistant Relay Server
(/api/approvals/request) and blocks until the mobile user approves or declines
via /api/approvals/status/<request_id>, or until timeout.

Exit codes:
  0 - Approved by user
  1 - Declined by user, timed out, or relay unreachable
"""

import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.request


def _http_json(url, method="GET", payload=None, timeout=10.0, auth_token=None):
    """Performs an HTTP JSON request using only Python stdlib."""
    data = None
    headers = {"Accept": "application/json"}
    token = (auth_token if auth_token is not None else os.environ.get("RELAY_AUTH_TOKEN", "")).strip()
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if payload is not None:
        data = json.dumps(payload).encode("utf-8")
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        raw = resp.read().decode("utf-8")
        return json.loads(raw) if raw else {}


def request_approval(base_url, action, details="", session_id="", timeout=10.0, auth_token=None):
    """Creates a pending approval request on the relay server and returns its metadata."""
    url = f"{base_url.rstrip('/')}/api/approvals/request"
    return _http_json(
        url,
        method="POST",
        payload={
            "action": action,
            "details": details,
            "session_id": session_id,
        },
        timeout=timeout,
        auth_token=auth_token,
    )


def get_approval_status(base_url, request_id, timeout=10.0, auth_token=None):
    """Fetches the current status of an approval request from the relay server."""
    url = f"{base_url.rstrip('/')}/api/approvals/status/{request_id}"
    return _http_json(url, method="GET", timeout=timeout, auth_token=auth_token)


def wait_for_approval(
    base_url,
    action,
    details="",
    session_id="",
    timeout_seconds=300.0,
    poll_interval=2.0,
    auth_token=None,
):
    """
    Submits an approval request and polls until approved, declined, or timed out.
    Returns a tuple: (approved: bool, status_dict: dict).
    """
    created = request_approval(
        base_url=base_url,
        action=action,
        details=details,
        session_id=session_id,
        auth_token=auth_token,
    )
    request_id = created.get("request_id")
    if not request_id:
        raise RuntimeError(f"Relay server did not return request_id: {created}")

    print(
        f"[permission_gate] Request {request_id} pending mobile approval: {action}",
        flush=True,
    )

    deadline = time.monotonic() + max(0.1, float(timeout_seconds))
    while True:
        status_data = get_approval_status(base_url, request_id, auth_token=auth_token)
        status = str(status_data.get("status", "pending")).lower()
        if status == "approved":
            print(f"[permission_gate] Request {request_id} APPROVED.", flush=True)
            return True, status_data
        if status in ("declined", "denied"):
            reason = status_data.get("reason", "")
            suffix = f" ({reason})" if reason else ""
            print(
                f"[permission_gate] Request {request_id} DECLINED{suffix}.",
                flush=True,
            )
            return False, status_data
        if time.monotonic() >= deadline:
            print(
                f"[permission_gate] Request {request_id} TIMED OUT after {timeout_seconds}s.",
                flush=True,
            )
            return False, {"request_id": request_id, "status": "timeout"}
        time.sleep(poll_interval)


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="Request interactive Approve/Decline permission from PocketAssistant."
    )
    parser.add_argument("--action", required=True, help="Short description of the action.")
    parser.add_argument("--details", default="", help="Detailed context, command, or diff.")
    parser.add_argument("--session-id", default="", help="Optional Claude session ID.")
    parser.add_argument("--host", default="127.0.0.1", help="Relay host (default: 127.0.0.1).")
    parser.add_argument("--port", type=int, default=8765, help="Relay port (default: 8765).")
    parser.add_argument(
        "--timeout",
        type=float,
        default=300.0,
        help="Max seconds to wait for approval (default: 300).",
    )
    parser.add_argument(
        "--poll-interval",
        type=float,
        default=2.0,
        help="Polling interval in seconds (default: 2).",
    )
    parser.add_argument(
        "--token",
        default=None,
        help="Optional Bearer token for relay authentication (defaults to RELAY_AUTH_TOKEN env var).",
    )
    args = parser.parse_args(argv)

    base_url = f"http://{args.host}:{args.port}"
    try:
        approved, _ = wait_for_approval(
            base_url=base_url,
            action=args.action,
            details=args.details,
            session_id=args.session_id,
            timeout_seconds=args.timeout,
            poll_interval=args.poll_interval,
            auth_token=args.token,
        )
        return 0 if approved else 1
    except (urllib.error.URLError, RuntimeError, OSError) as exc:
        print(f"[permission_gate] Error: {exc}", file=sys.stderr, flush=True)
        return 1


if __name__ == "__main__":
    sys.exit(main())
