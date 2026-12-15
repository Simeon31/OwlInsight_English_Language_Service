# OwlInsight English Language Service

## Overview

OwlInsight is a Spring Boot service for storing English grammar documents and
suggestions, and for building a retrieval-augmented generation (RAG) knowledge
base from a grammar reference PDF.

The current implementation uses:

| Area | Technology |
|---|---|
| Application framework | Spring Boot 4.1.2 |
| Language/runtime | Java 21 |
| Persistence | MongoDB and MongoDB Atlas Vector Search |
| Embeddings | LangChain4j with Ollama |
| Document parsing | Apache PDFBox |
| Testing | JUnit, Spring Boot test slices, Testcontainers |
| Local orchestration | Docker Compose |

## Architectural pattern

The code follows a layered architecture with domain-oriented boundaries:

```text
Presentation (pl)
        |
Business logic (bll)
        |
Domain models and interfaces (domain, bll.interfaces, dal.interfaces)
        |
Data access (dal)
        |
Infrastructure integrations (MongoDB, Ollama, LangChain4j)
```

The application also uses a ports-and-adapters style at important integration
boundaries. For example, `KnowledgeBase` is a business-facing interface while
`LangChainKnowledgeBase` is the infrastructure adapter:

```java
public interface KnowledgeBase {
    void ingestGrammarReference();
}
```

```java
@Component
public class LangChainKnowledgeBase implements KnowledgeBase {
    private final EmbeddingModel embeddingModel;
    private final EmbeddingStore<TextSegment> store;

    public LangChainKnowledgeBase(
            EmbeddingModel embeddingModel,
            EmbeddingStore<TextSegment> store) {
        this.embeddingModel = embeddingModel;
        this.store = store;
    }
}
```

This keeps RAG orchestration independent from the concrete embedding store and
allows the infrastructure implementation to be replaced without changing
`RagService`.

## Latest features

### 1. RAG ingestion pipeline

The service can load `src/main/resources/docs/College_ESL_Writers.pdf`, parse it,
split it into overlapping text segments, generate embeddings, and store those
embeddings in MongoDB:

```java
Document document = FileSystemDocumentLoader.loadDocument(
        Path.of("src/main/resources/docs/College_ESL_Writers.pdf"),
        new ApachePdfBoxDocumentParser());

DocumentSplitter splitter = DocumentSplitters.recursive(350, 150);

EmbeddingStoreIngestor.builder()
        .documentSplitter(splitter)
        .embeddingModel(embeddingModel)
        .embeddingStore(store)
        .build()
        .ingest(document);
```

The recursive splitter uses 350-token-sized chunks with 150 tokens of overlap.
The overlap helps preserve context between adjacent chunks during retrieval.

### 2. Configurable semantic retrieval

The RAG adapter exposes a LangChain4j content retriever backed by the MongoDB
embedding store:

```java
@Bean
public ContentRetriever contentRetriever() {
    return EmbeddingStoreContentRetriever.builder()
            .embeddingModel(embeddingModel)
            .embeddingStore(store)
            .maxResults(4)
            .minScore(0.7)
            .build();
}
```

Only the four highest-scoring results with a similarity score of at least `0.7`
are returned. This provides a bounded and relevance-filtered context for later
language-analysis features.

### 3. Ollama embedding integration

Embedding generation is configured through Spring properties rather than being
hard-coded into the RAG pipeline:

```java
@Bean
public EmbeddingModel embeddingModel() {
    return OllamaEmbeddingModel.builder()
            .baseUrl(baseUrl)
            .modelName(embeddingModel)
            .build();
}
```

The default model is `qwen3-embedding:4b`, and the Ollama endpoint can be
overridden with `OLLAMA_BASE_URL`.

### 4. MongoDB vector-store configuration

MongoDB connectivity and vector index settings are externalized:

```yaml
mongodb:
  uri: ${MONGODB_URI}
  database: ${MONGODB_DATABASE:owlinsight}
  collection: ${MONGODB_COLLECTION:documents}
  vector-index: ${MONGODB_VECTOR_INDEX:vector_index}
```

The embedding store uses the configured database, collection, and Atlas vector
index:

```java
return MongoDbEmbeddingStore.builder()
        .fromClient(mongoClient)
        .databaseName(databaseName)
        .collectionName(collectionName)
        .indexName(vectorIndexName)
        .createIndex(false)
        .build();
```

The index is expected to be managed in MongoDB Atlas, which is why
`createIndex(false)` is used.

### 5. Optional startup ingestion

Ingestion is no longer forced during every application startup:

```java
@Bean
@ConditionalOnProperty(
        name = "rag.ingest-on-startup",
        havingValue = "true",
        matchIfMissing = true)
CommandLineRunner ingestOnStartUp(RagService ragService) {
    return args -> ragService.ingest();
}
```

It is disabled by default in `application.yml`:

```yaml
rag:
  ingest-on-startup: ${RAG_INGEST_ON_STARTUP:false}
```

Set `RAG_INGEST_ON_STARTUP=true` when the reference document should be ingested
automatically.

### 6. REST endpoints for grammar documents and suggestions

The presentation layer exposes separate REST resources:

```java
@RestController
@RequestMapping("/api/grammar-documents")
public class GrammarDocumentController {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GrammarDocumentResponse save(
            @RequestBody GrammarDocumentRequest request) {
        // Request DTO -> domain model -> business service
    }
}
```

```java
@RestController
@RequestMapping("/api/suggestions")
public class SuggestionController {
    @GetMapping
    public List<SuggestionResponse> findAll() {
        return service.findAll()
                .stream()
                .map(SuggestionResponse::from)
                .toList();
    }
}
```

Available endpoint shapes:

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/grammar-documents` | Store a grammar document |
| `GET` | `/api/grammar-documents/{id}` | Retrieve one document |
| `GET` | `/api/grammar-documents` | Retrieve all documents |
| `POST` | `/api/suggestions` | Store a grammar suggestion |
| `GET` | `/api/suggestions` | Retrieve all suggestions |
| `POST` | `/api/analyses` | Submit a text; returns 202 and runs the analysis in the background |
| `GET` | `/api/analyses/{id}` | Retrieve one analysis; poll until `status` is `COMPLETED` or `FAILED` |
| `POST` | `/api/analyses/{id}/rerun` | Queue a `FAILED` analysis again |
| `GET` | `/api/analyses?page=0&size=20` | List the user's past analyses, newest first (`X-User-Id` header, `size` up to 100) |

**Background analyses.** A review calls the language model twice and takes tens of seconds,
so no HTTP request waits for it. `POST /api/analyses` stores the text with status `QUEUED`
and returns at once; `AnalysisProcessor` reviews it on a small thread pool
(`ANALYSIS_WORKER_THREADS`, `ANALYSIS_QUEUE_CAPACITY`) and moves it through `PROCESSING` to
`COMPLETED` or `FAILED`. A failed analysis has a `failureReason` and can be re-run. The queue
is in memory: analyses interrupted by a restart are marked `FAILED` on the next startup, which
assumes a single running instance. The Java service works the same way.

DTOs are used at the HTTP boundary so API payloads do not expose persistence
documents directly.

### 7. Repository adapters and domain mapping

MongoDB repositories are hidden behind domain-facing store interfaces. The
adapter converts between persistence documents and domain models:

```java
@Repository
public class GrammarDocumentMongoStore
        implements GrammarDocumentStore {

    @Override
    public Optional<GrammarDocument> findById(String id) {
        return repository.findById(id).map(this::toModel);
    }
}
```

This separation keeps MongoDB-specific repository types inside the data-access
layer and makes business services easier to test.

**Audit log.** Every submitted, completed, failed or re-run analysis and every decision (accept, reject, undo) adds an
`audit_event` document with the user, analysis, suggestion, old and new value, model,
prompt version and time. The stores insert it in the same MongoDB transaction as the
change, and `AuditEventMongoRepository` only offers `insert`, so the application never
changes an event. Transactions need a replica set, which Atlas always is. The Java
service stores the same fields. A failed analysis' event has the reason in `detail`.

### 8. Containerized local dependencies and integration tests

Docker Compose runs the application with Ollama and a one-time model download:

```yaml
ollama-model:
  image: ollama/ollama:0.12.6
  environment:
    OLLAMA_HOST: http://ollama:11434
  depends_on:
    ollama:
      condition: service_healthy
  command: ["ollama pull qwen3-embedding:4b"]
```

The one-time model container points the Ollama CLI at the `ollama` service;
without this setting it tries to connect to a server inside its own container.

Integration tests use Testcontainers for MongoDB and Ollama. A Docker-compatible
engine must be running before those tests can start.

## Configuration and startup

For local development:

1. Copy `.env.example` to `.env` if you need to override the MongoDB database
   or collection settings.
2. Create `.secrets/MONGODB_URI` and put the full MongoDB connection URI there.
   This file is ignored by Git and mounted as a Docker secret; it is not passed
   as a container environment variable.
3. Start Docker Desktop.
4. Run `docker compose up --build`.

The application listens on `http://localhost:8081` by default; Ollama is
exposed on port `11434`. If host port `8081` is occupied, set `HOST_PORT` in
`.env` to another available port (for example, `8082`). `SERVER_PORT` controls
the application port inside the container and when running the app directly.

For a normal application startup without automatic ingestion:

```bash
RAG_INGEST_ON_STARTUP=false
```

To ingest the grammar reference during startup:

```bash
RAG_INGEST_ON_STARTUP=true
```

## Testing notes

The repository includes:

- MongoDB data-slice tests for documents and suggestions.
- RAG ingestion integration tests using MongoDB and Ollama containers.
- A Spring Boot application context test.

Run the test suite with Maven:

```bash
./mvnw test
```

On Windows:

```powershell
.\mvnw.cmd test
```

Integration tests that use Testcontainers require Docker to be available.
