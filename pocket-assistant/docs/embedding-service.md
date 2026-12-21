# Embedding Service

The Embedding Service provides a standardized interface for converting text strings into vector embeddings (arrays of floats). These embeddings are used for semantic search, document clustering, and Retrieval-Augmented Generation (RAG) within the Pocket Assistant application.

## Architecture

### Interface: `EmbeddingService`
The `EmbeddingService` interface decouples the embedding generation logic from the rest of the application, allowing for different backends (e.g., local models vs. remote relay services).

- `generateEmbedding(text: String)`: Returns a `Result<FloatArray>` for a single string.
- `generateEmbeddings(texts: List<String>)`: Returns a `Result<List<FloatArray>>` for a list of strings.

### Implementation: `RelayEmbeddingService`
The `RelayEmbeddingService` is the primary implementation. It delegates the heavy lifting to the `ClaudeRelayService`.

**Data Transformation Flow:**
1. **Input**: `List<String>` (Text to embed).
2. **Request**: Sent via `ClaudeRelayService.fetchEmbeddings`.
3. **Transport**: The host relay server computes the embeddings.
4. **Response**: Received as a `List<List<Float>>` via JSON serialization.
5. **Transformation**: The `RelayEmbeddingService` converts the `List<Float>` inner lists into `FloatArray` for better performance and compatibility with Android-side vector operations.

## Testing Strategy

To ensure reliability and maintainability, the Embedding Service is tested at two levels:

### 1. Logic and Integration Testing (`EmbeddingServiceTest.kt`)
We use a **Fake Object** pattern to isolate the service from the network.
- `FakeClaudeRelayService`: Mocks the behavior of the relay server, allowing us to simulate:
    - Successful embedding generation with predefined vectors.
    - Network failures and exceptions to verify error handling.
- **Coverage**: Validates that single and multiple embedding requests are handled correctly and that `Result` types are propagated as expected.

### 2. Serialization Testing (`ClaudeRelayServiceTest.kt`)
Because embeddings are transmitted as nested JSON arrays (`[[0.1, 0.2], [0.3, 0.4]]`), we have specific tests to ensure:
- `kotlinx.serialization` correctly decodes these into `List<List<Float>>`.
- Precision is maintained during the round-trip of serialization and deserialization.

## Usage

```kotlin
val embeddingService: EmbeddingService = RelayEmbeddingService(relayService, hostIp)
val result = embeddingService.generateEmbedding("Hello world")

result.onSuccess { vector ->
    // Use vector for semantic search
}.onFailure { error ->
    // Handle error
}
```
