# Guide: writing `AgentLoop`

`AgentLoop` is the one piece of Stage 1 that I write myself (CLAUDE.md, ground rule 1). This guide collects everything needed: what it must do, what is already built around it, and a step-by-step path. It describes *what* to build, not the code.

Related: [technical.md](../technical.md) (rules, tool contracts, `LlmClient`), [architecture.md](../architecture.md) (sequence diagram), [ADR 0003](../decisions/0003-hand-written-agent-loop.md) (why hand-written).

## What an agent loop is

The model never runs code. It reads tool *descriptions* and replies either with text (done) or with a request to call tools. My code runs the tools and sends the results back. Repeat until the model answers in text.

```
messages = [system prompt, user question]
repeat (at most 6 times):
    response = model(messages, tool definitions)
    if response has no tool calls: return response text
    add the model's tool-call message to messages
    for each tool call: run the tool, add its result (tied to the call's id)
fallback answer
```

Example for "what's my date of birth?":

| Turn | Who | Content |
|---|---|---|
| 1 | me → model | system prompt, question, tool definitions |
| 2 | model → me | tool call `search_docs {"query":"date of birth"}` |
| 3 | me → model | tool result `[{"id":40,"title":"Transfer Certificate",...}]` |
| 4 | model → me | tool call `get_doc_details {"doc_id":40}` |
| 5 | me → model | tool result `{"fields":{"date_of_birth":{"value":"..."}}}` |
| 6 | model → me | text: "From your Transfer Certificate: ..." → done |

## Rules it must follow (from technical.md)

- At most **6 steps** (`MAX_STEPS = 6`); after that, return a fallback message.
- **Log every step** (step number, tool name, sizes), never document text or tool results.
- **Write every run** to `agent_runs` (question, steps, answer, model, tokens).
- `steps_json` must not contain document text or full ID numbers.

## What already exists

| Need | Use | Where |
|---|---|---|
| Talk to the model | `llm.chat(messages, tools)` → `LlmResponse` | `llm/LlmClient.java` |
| Model name for logs | `llm.model()` | `llm/LlmClient.java` |
| Build messages | `Message.system(..)`, `Message.user(..)`, `Message.toolResult(callId, json)` | `llm/Message.java` |
| The model's reply | `content()`, `toolCalls()`, `hasToolCalls()`, `finishReason()`, `usage()` | `llm/LlmResponse.java` |
| Put the reply in history | `response.toMessage()` | `llm/LlmResponse.java` |
| One requested call | `id()`, `name()`, `argumentsJson()` | `llm/ToolCall.java` |
| Tool definitions to send | `registry.specs()` | `tools/ToolRegistry.java` |
| Find a tool by name | `registry.find(name)` → `Optional<Tool>` | `tools/ToolRegistry.java` |
| Run a tool | `tool.execute(argumentsJson)` → JSON string | `tools/Tool.java` |
| Token totals | `usage.plus(other)`, start from `Usage.NONE` | `llm/Usage.java` |
| System prompt | `SystemPrompt.forDate(LocalDate.now())` | `agent/SystemPrompt.java`, `resources/prompts/system.txt` |
| Save the run | `store.saveAgentRun(new AgentRun(question, stepsJson, answer, model, tokensIn, tokensOut))` | `store/DocumentStore.java` |

Tools available: `search_docs`, `get_doc_details`, `send_doc`. Bad arguments come back as `{"error": "..."}` (not exceptions), so the model can fix its call. Other failures (Drive down, Telegram error) may throw.

## Class shape

- `src/main/java/dev/anudeep/docbot/agent/AgentLoop.java`
- `@Component`, `implements Agent` → the Telegram bot and the `ask` command find it automatically.
- Constructor takes `LlmClient`, `ToolRegistry`, `DocumentStore` (Spring fills them in).
- `public String answer(String question)`.

## Try it after every step

```powershell
mvn spring-boot:run "-Dspring-boot.run.arguments=ask <question>"
```

Each try costs a fraction of a cent.

## Steps

### Step 1: empty class that runs
Return `"echo: " + question`.
✅ `ask hello` prints `A: echo: hello`.

### Step 2: one model call, no tools
Build the message list (system prompt + question), call `llm.chat(messages, List.of())`, return `content()`. Add the constructor.
✅ `ask hello` gives a friendly reply; `ask what is my date of birth` says it can't find it (no tools yet).

### Step 3: tools offered, calls only printed
Pass `registry.specs()`. If `hasToolCalls()`, print each call's `name()` and `argumentsJson()` and return a placeholder.
✅ `ask send my 10th marksheet` prints something like `search_docs {"query":"10th marksheet"}`. Try several questions and watch what it chooses.

### Step 4: run tools and loop
Up to 6 times: call the model; no tool calls → return content; otherwise append `response.toMessage()`, run each call, append `Message.toolResult(call.id(), result)`, repeat.
✅ `ask what is my date of birth` answers and names the document. With the bot configured, `ask send my 10th marksheet` delivers the file in Telegram.

### Step 5: edge cases, logging, recording
Decide and handle:
- Tool name that doesn't exist → what result goes back to the model?
- Tool throws → catch? what result?
- 6 steps used → fallback text?
- No text and no tool calls → what to return?

Then log each step, sum `Usage` over calls, and call `saveAgentRun` at the end (also on fallback).
✅ `ask send my driving licence` says it's not indexed without looping; the run appears in `agent_runs`.

## Things worth understanding (not just doing)

- Why the assistant's tool-call message must be added to history **before** the tool results.
- What `tool_call_id` ties together, and what happens with two tool calls in one reply.
- Why tool errors are returned as results instead of thrown.
- Why there is a step limit at all.
- What the model sees vs. what my code sees (descriptions/schemas vs. Java).

## Done when

- [ ] Steps 1–5 work from `ask`.
- [ ] "send my PAN card" from the phone delivers the file (Stage 1 gate).
- [ ] Reviewed (ask Claude for a review), tests added with a fake `LlmClient`.
- [ ] Roadmap item ticked.
