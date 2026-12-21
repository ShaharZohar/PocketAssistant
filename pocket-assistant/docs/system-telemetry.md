# System Telemetry & Remote Control

The System Telemetry and Remote Control features allow the Pocket Assistant Android app to monitor the host machine's health and interact with the Claude Code CLI session from a mobile device.

## 📡 Architecture

The system follows a Polling-based update pattern where the Android app queries the `ClaudeRelayService` at regular intervals.

### 1. System Telemetry (`SystemStatsScreen`)
The Telemetry screen provides a "mission control" view of the host machine.

**Data Flow:**
`AssistantViewModel` $\rightarrow$ `ClaudeRelayService.fetchSystemProcesses` $\rightarrow$ `Relay Server` $\rightarrow$ `Host OS`

**Monitored Metrics:**
- **Hardware Resources**: CPU Usage (%), RAM Usage (GB), VRAM Usage (GB).
- **System Context**: Current active workspace path and name.
- **Agent State**: The currently active agent/subagent, the prompt they are working on, and the specific tool/step they are executing.
- **Process List**: A list of active relay-managed processes with their status and port.

### 2. Remote Approvals
To maintain an autonomous yet safe workflow, Claude Code may require human approval for destructive actions. This feature brings those requests to the mobile app.

**Workflow:**
1. **Polling**: `AssistantViewModel` polls `/api/approvals/pending` every 1.5s (during active tasks) or 4s (idle).
2. **Notification**: Pending requests are surfaced in the UI.
3. **Response**: The user selects `Approve` or `Decline` (with an optional reason), which is sent via `ClaudeRelayService.respondToApproval`.
4. **Execution**: The relay server forwards the decision to the Claude Code process, allowing it to proceed or abort.

### 3. Session Management
The app can remotely manage the lifecycle of the Claude Code session.

- **`closeSession`**: Sends a request to the relay server to terminate the active session, close the laptop terminal window, and wipe the `scratch/` directory for that session.
- **Clear All**: A global wipe of all active sessions to ensure a clean slate.

## 🛠️ Technical Specifications

### API Endpoints (Relay Server)
| Endpoint | Method | Description |
| :--- | :--- | :--- |
| `/api/processes` | `GET` | Returns `SystemProcessesResponse` (metrics, task, workspace, processes). |
| `/api/approvals/pending` | `GET` | Returns a list of `ApprovalRequest` objects. |
| `/api/approvals/respond/{id}` | `POST` | Sends an `ApprovalDecisionRequest` for a specific request ID. |
| `/api/claude/session/close` | `POST` | Closes a specific or all sessions. |

### Performance Considerations
- **Polling Intervals**: Adaptive polling is used to balance battery life and responsiveness.
- **Timeouts**: `ClaudeRelayService` is configured with a 10-minute request timeout to accommodate long-running agentic tasks.
